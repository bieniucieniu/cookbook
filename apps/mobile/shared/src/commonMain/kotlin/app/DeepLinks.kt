package com.bieniucieniu.cookbook.mobile.app

import com.bieniucieniu.cookbook.mobile.ui.nav.AppNavigator
import io.ktor.http.Url
import io.ktor.http.decodeURLPart
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/** A place in the app a link can open, named after the web's routes. */
sealed interface DeepLink {
    /** `/` and `/recipes/:id`. */
    data class Recipes(val id: Long?) : DeepLink

    /** `/recipes/:id/:step`. */
    data class Cook(val id: Long, val step: String?) : DeepLink

    /** `/recipes/new` ([id] null) and `/recipes/:id/edit`. */
    data class Edit(val id: Long?) : DeepLink
}

/**
 * Reads a link to a web route: `https://<any host>/recipes/12/edit`, or the app scheme
 * `cookbook://recipes/12/edit` (the first path segment is the URL's host there). Null for
 * anything else, including the login callback `cookbook://auth`.
 */
fun parseDeepLink(uri: String): DeepLink? {
    val url = runCatching { Url(uri.trim()) }.getOrNull() ?: return null
    val path = url.encodedPath.split('/').filter { it.isNotEmpty() }.map { it.decodeURLPart() }
    val segments = when (url.protocol.name) {
        APP_SCHEME -> listOf(url.host) + path
        "http", "https" -> path
        else -> return null
    }
    if (segments.isEmpty()) return DeepLink.Recipes(null)
    if (segments[0] != "recipes") return null
    val rest = segments.drop(1)
    if (rest.isEmpty()) return DeepLink.Recipes(null)
    if (rest == listOf("new")) return DeepLink.Edit(null)
    val id = rest[0].toLongOrNull() ?: return null
    return when {
        rest.size == 1 -> DeepLink.Recipes(id)
        rest.size == 2 && rest[1] == "edit" -> DeepLink.Edit(id)
        rest.size == 2 -> DeepLink.Cook(id, rest[1])
        else -> null
    }
}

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

private const val APP_SCHEME = "cookbook"

/**
 * Links handed to the app by the platform (Android intents, iOS `onOpenURL`), possibly before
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
