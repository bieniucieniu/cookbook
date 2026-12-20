package com.bieniucieniu.cookbook.mobile.app

import com.bieniucieniu.cookbook.mobile.ui.nav.AppNavigator
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/** Builds the back stack a link implies: the recipe under cook mode or the editor, as if tapped there. */
fun AppNavigator.open(link: DeepLink) {
    when (link) {
        is DeepLink.Recipes -> recipes(link.id)
        is DeepLink.Cook -> {
            recipes(link.id)
            cook(link.id, link.step)
        }
        is DeepLink.Edit -> {
            recipes(link.id)
            if (link.id == null) newRecipe() else editRecipe(link.id)
        }
    }
}

/**
 * Links handed to the app by the platform (`MainActivity` intents), possibly before
 * the UI exists. The shell drains them once its navigation is ready; the latest link wins.
 */
object DeepLinks {
    private val inbox = Channel<String>(Channel.CONFLATED)

    internal val links: Flow<String> = inbox.receiveAsFlow()

    /** Hands [uri] to the app. Links it cannot place are ignored. */
    fun open(uri: String) {
        inbox.trySend(uri)
    }
}
