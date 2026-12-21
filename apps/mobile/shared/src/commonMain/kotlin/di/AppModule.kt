package com.bieniucieniu.cookbook.mobile.di

import com.bieniucieniu.cookbook.api.CookbookApi
import app.cash.sqldelight.db.SqlDriver
import com.bieniucieniu.cookbook.mobile.auth.AuthRepository
import com.bieniucieniu.cookbook.mobile.data.ApiOrigin
import com.bieniucieniu.cookbook.mobile.data.Cache
import com.bieniucieniu.cookbook.mobile.data.CacheDriverFactory
import com.bieniucieniu.cookbook.mobile.data.Prefs
import com.bieniucieniu.cookbook.mobile.data.RecipeRepository
import com.bieniucieniu.cookbook.mobile.data.SessionToken
import com.bieniucieniu.cookbook.mobile.data.Stores
import com.bieniucieniu.cookbook.mobile.data.cookbookHttpClient
import com.bieniucieniu.cookbook.mobile.feature.editor.editorModule
import com.bieniucieniu.cookbook.mobile.feature.recipes.recipesModule
import com.bieniucieniu.cookbook.mobile.feature.settings.settingsModule
import com.bieniucieniu.cookbook.mobile.ui.common.Messenger
import io.ktor.client.HttpClient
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
val AppScope = named("appScope")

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
    single<CoroutineScope>(AppScope) { CoroutineScope(SupervisorJob() + Dispatchers.Main) } onClose { it?.cancel() }
    single { SessionToken(get()) }
    single<HttpClient> { cookbookHttpClient(get()) } onClose { it?.close() }
    single { CookbookApi(get(BaseUrl), get()) }
    single<SqlDriver> { get<CacheDriverFactory>().create() } onClose { it?.close() }
    single { Cache(get()) }
    single { Stores(get(), get()) }
    single { Prefs(get(), get(AppScope)) }
    single { RecipeRepository(get(), get(), get(), get(BaseUrl), get(AppScope)) }
    single { AuthRepository(get(), get(), get(), get(), get(BaseUrl), get(AppScope)) }
    single { Messenger() }
}

/** The platform module, the core graph, and each feature's module, for `KoinApplication`. */
fun cookbookModules(origin: ApiOrigin, platform: Module): List<Module> =
    listOf(platform, appModule(origin), recipesModule, editorModule, settingsModule)
