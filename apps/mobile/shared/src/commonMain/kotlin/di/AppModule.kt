package com.bieniucieniu.cookbook.mobile.di

import com.bieniucieniu.cookbook.api.CookbookApi
import com.bieniucieniu.cookbook.mobile.auth.AuthRepository
import com.bieniucieniu.cookbook.mobile.data.Cache
import com.bieniucieniu.cookbook.mobile.data.CacheDriverFactory
import com.bieniucieniu.cookbook.mobile.data.Prefs
import com.bieniucieniu.cookbook.mobile.data.RecipeRepository
import com.bieniucieniu.cookbook.mobile.data.SessionToken
import com.bieniucieniu.cookbook.mobile.data.Stores
import com.bieniucieniu.cookbook.mobile.data.cookbookHttpClient
import com.bieniucieniu.cookbook.mobile.ui.ShellViewModel
import com.bieniucieniu.cookbook.mobile.ui.editor.EditorViewModel
import com.bieniucieniu.cookbook.mobile.ui.recipes.CookTimersViewModel
import com.bieniucieniu.cookbook.mobile.ui.recipes.RecipeListViewModel
import com.bieniucieniu.cookbook.mobile.ui.recipes.RecipeViewModel
import com.bieniucieniu.cookbook.mobile.ui.recipes.ShareViewModel
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.core.qualifier.named
import org.koin.dsl.module
import org.koin.dsl.onClose

private val BaseUrl = named("baseUrl")
private val AppScope = named("appScope")

/**
 * App graph. The platform module provides `TokenStore`, `AuthLauncher`, `CacheDriverFactory`,
 * `TimerAlerts`, and `PhotoPicker`. The app owns the one [HttpClient]; [CookbookApi] and Coil
 * borrow it.
 */
fun appModule(baseUrl: String) = module {
    single(BaseUrl) { baseUrl }
    single<CoroutineScope>(AppScope) { CoroutineScope(SupervisorJob() + Dispatchers.Main) }
    single { SessionToken(get()) }
    single<HttpClient> { cookbookHttpClient(get()) } onClose { it?.close() }
    single { CookbookApi(get(BaseUrl), get()) }
    single { Cache(get<CacheDriverFactory>().create()) }
    single { Stores(get(), get()) }
    single { Prefs(get(), get(AppScope)) }
    single { RecipeRepository(get(), get(), get(), get(BaseUrl)) }
    single { AuthRepository(get(), get(), get(), get(), get(BaseUrl), get(AppScope)) }

    viewModelOf(::ShellViewModel)
    viewModelOf(::RecipeListViewModel)
    viewModel { (id: Int) -> RecipeViewModel(id, get(), get()) }
    viewModel { CookTimersViewModel(get()) }
    viewModel { (id: Int) -> ShareViewModel(id, get()) }
    viewModel { (id: Int?) -> EditorViewModel(id, get(), get(), get()) }
}

/** Both modules, for `KoinApplication`. */
fun cookbookModules(baseUrl: String, platform: Module): List<Module> = listOf(platform, appModule(baseUrl))
