package com.bieniucieniu.cookbook.mobile.ios

import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import com.bieniucieniu.cookbook.mobile.auth.AuthLauncher
import com.bieniucieniu.cookbook.mobile.auth.TokenStore
import com.bieniucieniu.cookbook.mobile.data.ApiOrigin
import com.bieniucieniu.cookbook.mobile.data.ApiOriginStore
import com.bieniucieniu.cookbook.mobile.data.CacheDriverFactory
import com.bieniucieniu.cookbook.mobile.data.Prefs
import com.bieniucieniu.cookbook.mobile.data.ThemeChoice
import com.bieniucieniu.cookbook.mobile.data.buildPresets
import com.bieniucieniu.cookbook.mobile.di.AppScope
import com.bieniucieniu.cookbook.mobile.di.cookbookModules
import com.bieniucieniu.cookbook.mobile.platform.PhotoPicker
import com.bieniucieniu.cookbook.mobile.platform.TimerAlerts
import com.bieniucieniu.cookbook.mobile.ui.common.Message
import com.bieniucieniu.cookbook.mobile.ui.common.Messenger
import com.bieniucieniu.cookbook.mobile.ui.theme.BrandDark
import com.bieniucieniu.cookbook.mobile.ui.theme.BrandLight
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.koin.core.Koin
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import kotlin.experimental.ExperimentalNativeApi
import platform.Foundation.NSBundle

private val iosPlatformModule = module {
    single { TokenStore() }
    single { AuthLauncher() }
    single { CacheDriverFactory() }
    single { TimerAlerts() }
    single { PhotoPicker() }
}

/** The simulator shares the Mac's network. */
private const val DEFAULT_API_URL = "http://127.0.0.1:8080"

/**
 * API origin from the `CookbookApiUrl` Info.plist key, which Xcode fills from the
 * `COOKBOOK_API_URL` build setting (`iosApp/Config/Cookbook.xcconfig`, overridable in the
 * gitignored `Local.xcconfig` or on the `xcodebuild` command line).
 */
private fun apiUrl(): String {
    val value = NSBundle.mainBundle.objectForInfoDictionaryKey("CookbookApiUrl") as? String
    return value?.trim()?.takeIf { it.isNotEmpty() && !it.startsWith("$(") } ?: DEFAULT_API_URL
}

/** The app's theme as SwiftUI needs it: [scheme] is "system", "light" or "dark"; tints are ARGB. */
class Appearance(val scheme: String, val tintLight: Long, val tintDark: Long)

/** One message for the Swift toast. Call [act] or [dismiss] once; [onWithdraw] fires if the app takes it back. */
class MessageHandle internal constructor(
    val text: String,
    val action: String?,
    val indefinite: Boolean,
    private val done: CompletableDeferred<Boolean?>,
) {
    private var withdraw: (() -> Unit)? = null

    fun act() {
        done.complete(true)
    }

    fun dismiss() {
        done.complete(false)
    }

    fun onWithdraw(listener: () -> Unit) {
        withdraw = listener
    }

    internal fun withdrawn() {
        withdraw?.invoke()
    }
}

/** A running observation from Swift; [cancel] stops it. */
class Subscription internal constructor(private val job: Job) {
    fun cancel() {
        job.cancel()
    }
}

/**
 * The iOS app outside any composition: the Koin graph, the debug API-origin switch, per-recipe
 * view model stores, and the theme and messages the SwiftUI shell shows. SwiftUI owns navigation
 * (`iosApp/iosApp/Navigation`); each screen is its own `ComposeUIViewController` ([Screens]).
 */
object IosApp {
    private var started = false
    private var restartListener: (() -> Unit)? = null
    private val recipeStores = mutableMapOf<Long, RecipeStore>()

    /** The editor's view model stores, keyed by recipe id (-1: a new recipe). */
    private val editorStores = mutableMapOf<Long, RecipeStore>()

    /** Bumped on every origin switch; Swift keys its root on it so every screen is rebuilt. */
    var generation: Int = 0
        private set

    /** Starts the app graph once. */
    @OptIn(ExperimentalNativeApi::class)
    fun start() {
        if (started) return
        started = true
        // Debug builds (Xcode's Debug configuration links the debug framework) can switch the API origin in Settings.
        val store = if (kotlin.native.Platform.isDebugBinary) ApiOriginStore() else null
        val url = apiUrl()
        val presets = buildPresets(url)
        startGraph(store?.read() ?: presets.first(), presets, store)
    }

    private fun startGraph(origin: String, presets: List<String>, store: ApiOriginStore?) {
        val apiOrigin = ApiOrigin(origin, presets, store) { next ->
            // Koin is global: stop the old graph and its view models before the new one starts.
            stopKoin()
            recipeStores.values.forEach { it.viewModelStore.clear() }
            recipeStores.clear()
            editorStores.values.forEach { it.viewModelStore.clear() }
            editorStores.clear()
            startGraph(next, presets, store)
            generation++
            restartListener?.invoke()
        }
        startKoin { modules(cookbookModules(apiOrigin, iosPlatformModule)) }
    }

    /** [listener] runs after an origin switch has rebuilt the graph. */
    fun onRestart(listener: () -> Unit) {
        restartListener = listener
    }

    /**
     * The view model store shared by recipe [id]'s screens (recipe, cook), so the cooks count and
     * check marks carry between them. Swift releases it when no route shows the recipe.
     */
    internal fun recipeOwner(id: Long): ViewModelStoreOwner = recipeStores.getOrPut(id) { RecipeStore() }

    fun release(recipeId: Long) {
        recipeStores.remove(recipeId)?.viewModelStore?.clear()
    }

    /**
     * The view model store shared by the editor for [id] (-1: new) and its pickers (maker, links),
     * so they edit one draft. Swift releases it when no editor route is left.
     */
    internal fun editorOwner(id: Long): ViewModelStoreOwner = editorStores.getOrPut(id) { RecipeStore() }

    fun releaseEditor(id: Long) {
        editorStores.remove(id)?.viewModelStore?.clear()
    }

    /** The theme choice and tints, now and on every change. */
    fun observeAppearance(listener: (Appearance) -> Unit): Subscription {
        val koin = koin()
        val prefs = koin.get<Prefs>()
        val tintLight = BrandLight.primary.toArgb().toLong() and 0xFFFFFFFFL
        val tintDark = BrandDark.primary.toArgb().toLong() and 0xFFFFFFFFL
        return Subscription(
            koin.scope().launch {
                prefs.theme.collect { theme ->
                    val scheme = when (theme) {
                        ThemeChoice.System -> "system"
                        ThemeChoice.Light -> "light"
                        ThemeChoice.Dark -> "dark"
                    }
                    listener(Appearance(scheme, tintLight, tintDark))
                }
            },
        )
    }

    /** [Messenger] messages one at a time, each until it is acted on, dismissed, or withdrawn. */
    fun observeMessages(listener: (MessageHandle) -> Unit): Subscription {
        val koin = koin()
        val messenger = koin.get<Messenger>()
        return Subscription(koin.scope().launch { messenger.messages.collect { show(it, listener) } })
    }

    private suspend fun show(message: Message, listener: (MessageHandle) -> Unit) {
        // true: acted on, false: dismissed, null: withdrawn (neither callback runs).
        val done = CompletableDeferred<Boolean?>()
        val handle = MessageHandle(message.text, message.action, message.indefinite, done)
        val withdraw = message.owner?.invokeOnCompletion {
            if (done.complete(null)) handle.withdrawn()
        }
        listener(handle)
        when (done.await()) {
            true -> message.onAction()
            false -> message.onDismiss()
            null -> Unit
        }
        withdraw?.dispose()
    }

    private fun koin(): Koin = org.koin.mp.KoinPlatform.getKoin()

    private fun Koin.scope(): CoroutineScope = get(AppScope)
}

private class RecipeStore : ViewModelStoreOwner {
    override val viewModelStore = ViewModelStore()
}
