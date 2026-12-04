package com.bieniucieniu.cookbook.mobile.data

import io.ktor.http.URLProtocol
import io.ktor.http.parseUrl

/**
 * A debug build's API origin override (Android private SharedPreferences, iOS NSUserDefaults).
 * It sits outside the app graph and its cache database because the graph is built from it.
 */
expect class ApiOriginStore {
    fun read(): String?
    fun write(url: String?)
}

/**
 * The API origin the current app graph talks to. [buildDefault] is the build's origin (Android
 * `cookbook.apiUrl`, iOS `COOKBOOK_API_URL`). [editable] only in debug builds, which pass an
 * [ApiOriginStore] to `App`. [restart] tears the graph down and rebuilds it against the new origin.
 */
class ApiOrigin(
    val current: String,
    val buildDefault: String,
    private val store: ApiOriginStore?,
    private val restart: (String) -> Unit,
) {
    val editable: Boolean get() = store != null

    /** Saves [origin] (null: back to [buildDefault]) and rebuilds the app graph when it changes. */
    fun switchTo(origin: String?) {
        val store = store ?: return
        val next = origin?.takeIf { it != buildDefault }
        store.write(next)
        val target = next ?: buildDefault
        if (target != current) restart(target)
    }
}

/** `http(s)://host[:port]` with no trailing slash, or null when [input] is not one. */
fun normalizeOrigin(input: String): String? {
    val url = parseUrl(input.trim()) ?: return null
    if (url.protocol != URLProtocol.HTTP && url.protocol != URLProtocol.HTTPS) return null
    if (url.host.isBlank()) return null
    if (url.encodedPath.trim('/').isNotEmpty() || url.encodedQuery.isNotEmpty()) return null
    return buildString {
        append(url.protocol.name).append("://").append(url.host)
        if (url.specifiedPort != 0 && url.specifiedPort != url.protocol.defaultPort) append(':').append(url.specifiedPort)
    }
}
