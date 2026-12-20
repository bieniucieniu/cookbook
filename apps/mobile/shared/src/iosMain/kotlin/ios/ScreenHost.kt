package com.bieniucieniu.cookbook.mobile.ios

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.ComposeUIViewController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bieniucieniu.cookbook.mobile.data.Prefs
import com.bieniucieniu.cookbook.mobile.ui.glass.GlassAction
import com.bieniucieniu.cookbook.mobile.ui.glass.LocalNativeGlassFactory
import com.bieniucieniu.cookbook.mobile.ui.glass.NativeBarItem
import com.bieniucieniu.cookbook.mobile.ui.glass.dispatch
import com.bieniucieniu.cookbook.mobile.ui.glass.native
import com.bieniucieniu.cookbook.mobile.ui.theme.CookbookTheme
import org.koin.compose.koinInject
import platform.UIKit.UIColor
import platform.UIKit.UIViewController
import platform.UIKit.systemBackgroundColor

/** What a screen wants in its SwiftUI navigation bar. Items come back through [ScreenHandle.tap]. */
data class NativeBar(val title: String, val items: List<NativeBarItem>)

/** Cook mode's bottom toolbar, drawn by SwiftUI over the bottom of the screen. */
data class NativeBottomBar(val label: String, val progress: Double, val nextLabel: String, val canGoBack: Boolean)

/**
 * One screen's hosting controller and the chrome it asks SwiftUI for. Compose writes the bar
 * state ([ScreenBar], [GlassToolbar] iOS actuals); Swift listens and sends taps back.
 */
class ScreenHandle internal constructor() {
    lateinit var viewController: UIViewController
        internal set

    private var bar: NativeBar? = null
    private var actions: List<GlassAction> = emptyList()
    private var barListener: ((NativeBar) -> Unit)? = null

    private var bottomBar: NativeBottomBar? = null
    private var onPrevious: (() -> Unit)? = null
    private var onNext: (() -> Unit)? = null
    private var bottomBarListener: ((NativeBottomBar?) -> Unit)? = null

    fun onBar(listener: (NativeBar) -> Unit) {
        barListener = listener
        bar?.let(listener)
    }

    fun onBottomBar(listener: (NativeBottomBar?) -> Unit) {
        bottomBarListener = listener
        listener(bottomBar)
    }

    /** A bar tap: an action id, or `action/index` for a menu entry. */
    fun tap(id: String) {
        actions.dispatch(id)
    }

    fun previous() {
        onPrevious?.invoke()
    }

    fun next() {
        onNext?.invoke()
    }

    internal fun setBar(title: String, actions: List<GlassAction>) {
        this.actions = actions
        val next = NativeBar(title, actions.native())
        if (next != bar) {
            bar = next
            barListener?.invoke(next)
        }
    }

    internal fun setBottomBar(config: NativeBottomBar?, onPrevious: (() -> Unit)?, onNext: (() -> Unit)?) {
        this.onPrevious = onPrevious
        this.onNext = onNext
        if (config != bottomBar) {
            bottomBar = config
            bottomBarListener?.invoke(config)
        }
    }
}

/** The screen being composed, for the iOS chrome actuals. */
internal val LocalScreenHandle = staticCompositionLocalOf<ScreenHandle?> { null }

/** A screen in its own `ComposeUIViewController`: app theme, text size, and the glass factory. */
internal fun screen(content: @Composable () -> Unit): ScreenHandle {
    val handle = ScreenHandle()
    handle.viewController = ComposeUIViewController {
        CompositionLocalProvider(LocalScreenHandle provides handle, LocalNativeGlassFactory provides IosApp.glass) {
            ScreenTheme(content)
        }
    }
    // No white flash before the first Compose frame.
    handle.viewController.view.backgroundColor = UIColor.systemBackgroundColor
    return handle
}

@Composable
private fun ScreenTheme(content: @Composable () -> Unit) {
    val prefs = koinInject<Prefs>()
    val theme by prefs.theme.collectAsStateWithLifecycle()
    val textScale by prefs.textScale.collectAsStateWithLifecycle()
    CookbookTheme(theme, textScale) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface, content = content)
    }
}
