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
import com.bieniucieniu.cookbook.mobile.ui.common.LocalSheet
import com.bieniucieniu.cookbook.mobile.ui.common.SheetHeader

/** What a screen wants in the shared top bar. */
class BarConfig(val title: String, val onBack: (() -> Unit)?, val actions: List<GlassAction>)

/**
 * The one top bar outside the navigation stack. Screens register a [BarConfig] under their back
 * stack entry id ([LocalScreenKey]); [HostedTopBar] shows the one for the current entry. It stays
 * put while screens slide under it and switches to the next screen's content as soon as that
 * screen registers.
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

    internal fun configFor(entryKey: String?): BarConfig? {
        val next = entryKey?.let { configs[it] }
        if (next != null) shown = next
        return next ?: shown
    }
}

val LocalTopBarHost = staticCompositionLocalOf<TopBarHost?> { null }

/** The back stack entry id of the screen being composed. Set by [GlassHost]. */
val LocalScreenKey = compositionLocalOf<String?> { null }

/**
 * Under a [TopBarHost] the screen hands its bar to the shared bar and only reserves the bar's
 * height, so the scaffold's padding stays right. In a sheet it draws a plain [SheetHeader];
 * without a host (previews) it draws its own [GlassTopBar].
 */
@Composable
actual fun ScreenBar(title: String, onBack: (() -> Unit)?, actions: List<GlassAction>) {
    if (LocalSheet.current) {
        SheetHeader(title = title, onClose = onBack, actions = actions)
        return
    }
    val host = LocalTopBarHost.current
    val key = LocalScreenKey.current
    if (host == null || key == null) {
        GlassTopBar(title = title, onBack = onBack, actions = actions)
        return
    }
    SideEffect { host.set(key, BarConfig(title, onBack, actions)) }
    DisposableEffect(host, key) { onDispose { host.remove(key) } }
    Spacer(Modifier.fillMaxWidth().statusBarsPadding().height(TopBarHeight))
}

/** Draws the shared bar for the back stack entry [currentKey]. */
@Composable
fun HostedTopBar(host: TopBarHost, currentKey: String?, modifier: Modifier = Modifier) {
    val config = host.configFor(currentKey) ?: return
    GlassTopBar(title = config.title, onBack = config.onBack, actions = config.actions, modifier = modifier)
}
