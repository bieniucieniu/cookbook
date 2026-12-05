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
import com.bieniucieniu.cookbook.mobile.ui.common.LocalSheet
import com.bieniucieniu.cookbook.mobile.ui.common.SheetHeader

/** What a screen wants in the shared top bar. */
class BarConfig(val title: String, val onBack: (() -> Unit)?, val actions: List<GlassAction>)

/**
 * The one top bar outside the navigation stack. Screens register a [BarConfig] under their
 * screen key ([LocalScreenKey]); [HostedTopBar] shows the one for the current back stack entry.
 * It stays put while screens slide under it and switches to the next screen's content as soon
 * as that screen registers (on iOS the glass morphs between them).
 *
 * A destination that holds several screens (list and detail panes) tells the host which one
 * owns the bar with [HostedBarKey], or that none does when each pane draws its own.
 */
@Stable
class TopBarHost {
    private val configs = mutableStateMapOf<String, BarConfig>()

    /** Entry id to the screen key that owns its bar; [NO_BAR] hides the hosted bar. */
    private val owners = mutableStateMapOf<String, String>()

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

    internal fun setOwner(entryKey: String, screenKey: String?) {
        owners[entryKey] = screenKey ?: NO_BAR
    }

    internal fun removeOwner(entryKey: String) {
        owners.remove(entryKey)
    }

    /** [entryKey] null, or an entry whose panes draw their own bars, hides the bar. */
    internal fun configFor(entryKey: String?): BarConfig? {
        val key = entryKey?.let { owners[it] ?: it }
        if (key == NO_BAR) return null
        val next = key?.let { configs[it] }
        if (next != null) shown = next
        return next ?: shown
    }

    private companion object {
        const val NO_BAR = "\u0000none"
    }
}

val LocalTopBarHost = staticCompositionLocalOf<TopBarHost?> { null }

/** The key of the screen being composed: its back stack entry id, or a pane within it. Set by [GlassHost]. */
val LocalScreenKey = compositionLocalOf<String?> { null }

/** True inside a pane that sits beside another: each pane draws its own bar there. */
val LocalInPane = compositionLocalOf { false }

/** Height of the top bar below the status bar (iOS glass bar 56 dp, Material 3 bar 64 dp). */
internal expect val TopBarHeight: Dp

/**
 * A screen's top bar, for `Scaffold(topBar = …)`. Under a [TopBarHost] it hands its content to
 * the shared bar and only reserves the bar's height, so the scaffold's padding stays right. In a
 * sheet it draws a plain [SheetHeader]; in a side-by-side pane, or without a host (previews), it
 * draws its own [GlassTopBar].
 */
@Composable
fun ScreenBar(title: String, onBack: (() -> Unit)? = null, actions: List<GlassAction> = emptyList()) {
    if (LocalSheet.current) {
        SheetHeader(title = title, onClose = onBack, actions = actions)
        return
    }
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

/**
 * For a destination with several screens: the hosted bar for [entryKey] shows the screen
 * registered under [screenKey], or nothing when [screenKey] is null (each pane draws its own).
 */
@Composable
fun HostedBarKey(entryKey: String, screenKey: String?) {
    val host = LocalTopBarHost.current ?: return
    SideEffect { host.setOwner(entryKey, screenKey) }
    DisposableEffect(host, entryKey) { onDispose { host.removeOwner(entryKey) } }
}

/** Draws the shared bar for the back stack entry [currentKey]. */
@Composable
fun HostedTopBar(host: TopBarHost, currentKey: String?, modifier: Modifier = Modifier) {
    val config = host.configFor(currentKey) ?: return
    GlassTopBar(title = config.title, onBack = config.onBack, actions = config.actions, modifier = modifier)
}
