package com.bieniucieniu.cookbook.mobile.app

import com.bieniucieniu.cookbook.mobile.auth.APP_SCHEME
import io.ktor.http.Url
import io.ktor.http.decodeURLPart

/**
 * A place in the app a link can open, named after the web's routes. Shared parsing only: each
 * platform turns it into its own back stack (Android `AppNavigator.open`, iOS `Router.open`).
 */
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
