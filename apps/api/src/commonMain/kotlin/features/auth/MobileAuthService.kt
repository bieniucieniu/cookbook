package com.bieniucieniu.cookbook.features.auth

import com.bieniucieniu.cookbook.core.http.ApiException
import com.bieniucieniu.cookbook.core.http.workosNotConfigured
import com.bieniucieniu.cookbook.features.mcp.bearerToken
import com.bieniucieniu.cookbook.workos.AuthorizationUrlOptions
import com.bieniucieniu.cookbook.workos.WorkOS
import com.bieniucieniu.cookbook.workos.WorkOSException
import com.bieniucieniu.cookbook.workos.pkceS256
import com.bieniucieniu.cookbook.workos.secureEquals
import com.bieniucieniu.cookbook.workos.sha256Hex
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.encodeURLParameter
import io.ktor.server.application.ApplicationCall
import kotlinx.serialization.Serializable

/** Where the mobile callback sends the one-time code. Both apps register this scheme. */
const val MOBILE_RETURN_URL = "cookbook://auth"

/** How long the app has to trade the one-time code for a session. */
const val MOBILE_HANDOFF_TTL_SECONDS = 60L

@Serializable
data class MobileTokenRequest(val code: String, val codeVerifier: String)

@Serializable
data class MobileTokenResponse(val token: String, val expiresAt: Long)

private val challengePattern = Regex("^[A-Za-z0-9_-]{43}$")

/** An S256 PKCE challenge is base64url (no padding) of a SHA-256, so exactly 43 characters. */
fun isPkceChallenge(value: String): Boolean = challengePattern.matches(value)

/**
 * Why a handoff cannot be redeemed, or null when it can.
 * Checked after the row is deleted, so a code is single use whatever the outcome.
 */
fun handoffProblem(handoff: MobileHandoff?, codeVerifier: String, now: Long): String? = when {
    handoff == null -> "unknown or used code"
    handoff.expiresAt <= now -> "code expired"
    !secureEquals(pkceS256(codeVerifier), handoff.clientChallenge) -> "code verifier does not match"
    else -> null
}

/**
 * Native app login. The app runs AuthKit in the system browser with its own PKCE challenge. The server keeps
 * its own WorkOS PKCE as on the web, then hands the app a one-time code bound to the app's challenge.
 */
class MobileAuthService(
    private val config: AuthConfig,
    private val repository: AuthRepository,
    private val auth: AuthService,
    private val workos: WorkOS?,
) {
    suspend fun loginUrl(clientChallenge: String?): String {
        val client = workos ?: throw workosNotConfigured()
        if (clientChallenge == null || !isPkceChallenge(clientChallenge)) {
            throw ApiException(HttpStatusCode.BadRequest, listOf("code_challenge must be an S256 PKCE challenge"))
        }
        val state = client.randomToken()
        val issued = client.userManagement.getAuthorizationUrlWithPKCE(
            AuthorizationUrlOptions(
                redirectUri = config.mobileRedirectUri,
                state = state,
                provider = "authkit",
            ),
        )
        repository.insertMobileAttempt(state, issued.codeVerifier, clientChallenge, nowSeconds() + 600)
        return issued.url
    }

    /** Returns the app URL to redirect to, carrying the one-time code. */
    suspend fun callback(call: ApplicationCall): String {
        val client = workos ?: throw workosNotConfigured()
        val code = call.request.queryParameters["code"]
            ?: throw ApiException(HttpStatusCode.BadRequest, listOf("code is required"))
        val state = call.request.queryParameters["state"]
            ?: throw ApiException(HttpStatusCode.BadRequest, listOf("state is required"))
        val attempt = repository.mobileAttempt(state)
            ?: throw ApiException(HttpStatusCode.BadRequest, listOf("unknown login state"))
        repository.deleteMobileAttempt(state)
        if (attempt.expiresAt <= nowSeconds()) {
            throw ApiException(HttpStatusCode.BadRequest, listOf("login state expired"))
        }
        val signedIn = auth.signIn(call, code, attempt.codeVerifier)
        val handoff = client.randomToken()
        repository.insertMobileHandoff(
            codeHash = sha256Hex(handoff),
            userId = signedIn.user.id,
            workosSessionId = signedIn.workosSessionId,
            clientChallenge = attempt.clientChallenge,
            expiresAt = nowSeconds() + MOBILE_HANDOFF_TTL_SECONDS,
        )
        return "$MOBILE_RETURN_URL?code=${handoff.encodeURLParameter()}"
    }

    suspend fun token(request: MobileTokenRequest): MobileTokenResponse {
        val codeHash = sha256Hex(request.code)
        val handoff = repository.mobileHandoff(codeHash)
        if (handoff != null) repository.deleteMobileHandoff(codeHash)
        handoffProblem(handoff, request.codeVerifier, nowSeconds())?.let {
            throw ApiException(HttpStatusCode.BadRequest, listOf(it))
        }
        val session = auth.startSession(handoff!!.userId, handoff.workosSessionId)
        return MobileTokenResponse(session.token, session.expiresAt)
    }

    suspend fun logout(call: ApplicationCall) {
        val token = bearerToken(call.request.headers[HttpHeaders.Authorization]) ?: throw loginRequired()
        val tokenHash = sha256Hex(token)
        val session = repository.session(tokenHash) ?: throw loginRequired()
        repository.deleteSession(tokenHash)
        val sid = session.workosSessionId ?: return
        // Best effort: the local session is already gone, so a WorkOS failure does not fail the logout.
        try {
            workos?.userManagement?.revokeSession(sid)
        } catch (_: WorkOSException) {
        }
    }
}
