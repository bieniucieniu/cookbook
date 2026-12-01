package com.bieniucieniu.cookbook.mobile.data

import com.bieniucieniu.cookbook.api.defaultHttpClient
import com.bieniucieniu.cookbook.mobile.auth.TokenStore
import io.ktor.client.HttpClient
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.http.HttpHeaders
import io.ktor.http.encodedPath
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/**
 * The bearer session token, held in memory and persisted in [TokenStore]. [expired] fires when
 * a request that carried the token gets 401, so the app can sign out.
 */
class SessionToken(private val store: TokenStore) {
    private var current: String? = store.read()
    private val _expired = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val expired: SharedFlow<Unit> = _expired

    val present: Boolean get() = current != null

    fun get(): String? = current

    fun set(token: String?) {
        current = token
        store.write(token)
    }

    internal fun onUnauthorized(sent: String) {
        if (sent == current) _expired.tryEmit(Unit)
    }
}

/**
 * Platform engine + generated-client defaults + `Authorization: Bearer <session>`. Coil loads
 * photos through the same client, so private recipes' photos load too.
 */
fun cookbookHttpClient(token: SessionToken): HttpClient = defaultHttpClient {
    install(
        createClientPlugin("SessionBearer") {
            onRequest { request, _ ->
                token.get()?.let { request.headers[HttpHeaders.Authorization] = "Bearer $it" }
            }
            onResponse { response ->
                val sent = response.call.request.headers[HttpHeaders.Authorization]?.removePrefix("Bearer ")
                val isLogout = response.call.request.url.encodedPath.endsWith("/auth/mobile/logout")
                if (response.status.value == 401 && sent != null && !isLogout) token.onUnauthorized(sent)
            }
        },
    )
}
