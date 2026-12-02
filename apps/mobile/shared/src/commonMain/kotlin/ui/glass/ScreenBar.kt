package com.bieniucieniu.cookbook.mobile.ui.glass

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp

/** What a screen wants in the shared top bar. */
class BarConfig(val title: String, val onBack: (() -> Unit)?, val actions: List<GlassAction>)

/**
 * The one top bar outside the navigation stack. Screens register a [BarConfig] under their back
 * stack entry ([LocalScreenKey]); [HostedTopBar] shows the current entry's. It stays put while
 * screens slide under it and switches to the next screen's content as soon as that screen
 * registers (on iOS the glass morphs between them).
 */
@Stable
class TopBarHost {
    private val configs = mutableStateMapOf<String, BarConfig>()

    /**
     * The last config shown, kept until the next screen registers so the bar never blinks out.
     * Plain field: it is only a fallback read while composing the bar, not something to observe.
     */
    private var shown: BarConfig? = null

    internal fun set(key: String, config: BarConfig) {
        configs[key] = config
    }

    internal fun remove(key: String) {
        configs.remove(key)
    }

    /** [currentKey] null or a screen without a hosted bar (a two-pane layout) hides the bar. */
    internal fun configFor(currentKey: String?, hasBar: Boolean): BarConfig? {
        if (!hasBar) return null
        val next = currentKey?.let { configs[it] }
        if (next != null) shown = next
        return next ?: shown
    }
}

val LocalTopBarHost = staticCompositionLocalOf<TopBarHost?> { null }

/** The navigation back stack entry id of the screen being composed; set by [GlassHost]. */
val LocalScreenKey = compositionLocalOf<String?> { null }

/** True inside a two-pane layout: each pane draws its own bar there. */
val LocalInPane = compositionLocalOf { false }

/** Height of the top bar below the status bar (iOS glass bar 56 dp, Material 3 bar 64 dp). */
internal expect val TopBarHeight: Dp

/**
 * A screen's top bar, for `Scaffold(topBar = …)`. Under a [TopBarHost] it hands its content to
 * the shared bar and only reserves the bar's height, so the scaffold's padding stays right. In a
 * pane, or without a host (previews), it draws its own [GlassTopBar].
 */
@Composable
fun ScreenBar(title: String, onBack: (() -> Unit)? = null, actions: List<GlassAction> = emptyList()) {
    val host = LocalTopBarHost.current
    val key = LocalScreenKey.current
    if (host == null || key == null || LocalInPane.current) {
        GlassTopBar(title = title, onBack = onBack, actions = actions)
        return
    }
    SideEffect { host.set(key, BarConfig(title, onBack, actions)) }
    DisposableEffect(host, key) { onDispose { host.remove(key) } }
    Spacer(Modifier.fillMaxWidth().statusBarsPadding().height(TopBarHeight))
}

/** Draws the shared bar for [currentKey]. [hasBar] false (two-pane screens) hides it. */
@Composable
fun HostedTopBar(host: TopBarHost, currentKey: String?, hasBar: Boolean, modifier: Modifier = Modifier) {
    val config = host.configFor(currentKey, hasBar) ?: return
    GlassTopBar(title = config.title, onBack = config.onBack, actions = config.actions, modifier = modifier)
}
