package com.bieniucieniu.cookbook.mobile.auth

import com.bieniucieniu.cookbook.api.CookbookApi
import com.bieniucieniu.cookbook.api.client.models.MeResponse
import com.bieniucieniu.cookbook.api.client.models.MobileTokenRequest
import com.bieniucieniu.cookbook.mobile.data.SessionToken
import com.bieniucieniu.cookbook.mobile.data.Stores
import com.bieniucieniu.cookbook.mobile.data.bodyOrThrow
import io.ktor.http.Url
import io.ktor.http.encodeURLParameter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

/** What the app shell shows in the account slot. */
sealed interface Session {
    data object Unknown : Session
    data object SignedOut : Session
    data class SignedIn(val me: MeResponse) : Session
}

/** The app's URL scheme. The API's mobile callback redirects to `cookbook://auth?code=…`. */
const val CALLBACK_SCHEME = "cookbook"

/**
 * Native login (the `/api/v1/auth/mobile/…` routes). The app keeps a PKCE verifier, the system browser runs
 * AuthKit, the API hands back a one-time code bound to the challenge, and the app trades code plus
 * verifier for a bearer session token.
 */
class AuthRepository(
    private val api: CookbookApi,
    private val stores: Stores,
    private val tokens: SessionToken,
    private val launcher: AuthLauncher,
    private val baseUrl: String,
    scope: CoroutineScope,
) {
    val session: StateFlow<Session> = stores.stream(stores.account, Unit)
        .map { resource ->
            when (val me = resource.data?.me) {
                null -> if (resource.data != null || !tokens.present) Session.SignedOut else Session.Unknown
                else -> Session.SignedIn(me)
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, Session.Unknown)

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    init {
        // A 401 on a request that carried the token means the session is gone server-side.
        scope.launch { tokens.expired.collect { signOutLocally() } }
    }

    /** Returns an error message, or null on success or when the person cancelled. */
    suspend fun login(): String? {
        if (_busy.value) return null
        _busy.value = true
        try {
            val pkce = Pkce.create()
            val start = "${baseUrl.trimEnd('/')}/api/v1/auth/mobile/login?code_challenge=${pkce.challenge.encodeURLParameter()}"
            val callback = launcher.authenticate(start, CALLBACK_SCHEME) ?: return null
            val code = Url(callback).parameters["code"] ?: return "Login did not return a code"
            val issued = api.auth.mobileToken(MobileTokenRequest(code = code, codeVerifier = pkce.verifier)).bodyOrThrow()
            tokens.set(issued.token)
            stores.clearAll()
            refreshSignedInData()
            return null
        } catch (error: Exception) {
            return error.message ?: "Login failed"
        } finally {
            _busy.value = false
        }
    }

    suspend fun logout() {
        try {
            if (tokens.present) api.auth.mobileLogout()
        } catch (_: Exception) {
            // Offline: forget the token anyway. It expires server-side.
        }
        signOutLocally()
    }

    /**
     * Before the app switches API origins: end the session on the old server if it answers
     * quickly, and drop the token and everything cached from it, without refetching.
     */
    suspend fun forgetServer() {
        try {
            if (tokens.present) withTimeoutOrNull(3.seconds) { api.auth.mobileLogout() }
        } catch (_: Exception) {
            // Unreachable server is the usual reason to switch.
        }
        tokens.set(null)
        stores.clearAll()
    }

    private suspend fun signOutLocally() {
        tokens.set(null)
        stores.clearAll()
        refreshSignedInData()
    }

    /** Who is signed in and what they can see, fetched together. */
    private suspend fun refreshSignedInData() = coroutineScope {
        launch { stores.refresh(stores.account, Unit) }
        launch { stores.refresh(stores.recipes, Unit) }
        Unit
    }
}
