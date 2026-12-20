package com.bieniucieniu.cookbook.features.auth

import com.bieniucieniu.cookbook.core.http.ApiException
import com.bieniucieniu.cookbook.core.http.workosNotConfigured
import com.bieniucieniu.cookbook.workos.pkceS256
import com.bieniucieniu.cookbook.workos.secureEquals
import com.bieniucieniu.cookbook.workos.sha256Hex
import io.micronaut.http.HttpHeaders
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpStatus
import io.micronaut.serde.annotation.Serdeable
import io.micronaut.context.annotation.Context
import io.micronaut.context.annotation.Parallel
import java.net.URLEncoder

/** Where the mobile callback sends the one-time code. Both apps register this scheme. */
const val MOBILE_RETURN_URL = "cookbook://auth"

/** How long the app has to trade the one-time code for a session. */
const val MOBILE_HANDOFF_TTL_SECONDS = 60L

@Serdeable
data class MobileTokenRequest(val code: String, val codeVerifier: String)

@Serdeable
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
@Context
@Parallel
class MobileAuthService(
    private val config: AuthConfig,
    private val repository: AuthRepository,
    private val auth: AuthService,
) {
    private val workos: WorkOsAuth? get() = auth.workos

    suspend fun loginUrl(clientChallenge: String?): String {
        val client = workos ?: throw workosNotConfigured()
        if (clientChallenge == null || !isPkceChallenge(clientChallenge)) {
            throw ApiException(HttpStatus.BAD_REQUEST, listOf("code_challenge must be an S256 PKCE challenge"))
        }
        val state = randomToken()
        val issued = client.authorizationUrlWithPkce(config.mobileRedirectUri, state)
        repository.insertMobileAttempt(state, issued.codeVerifier, clientChallenge, nowSeconds() + 600)
        return issued.url
    }

    /** Returns the app URL to redirect to, carrying the one-time code. */
    suspend fun callback(request: HttpRequest<*>): String {
        workos ?: throw workosNotConfigured()
        val code = request.parameters["code"]
            ?: throw ApiException(HttpStatus.BAD_REQUEST, listOf("code is required"))
        val state = request.parameters["state"]
            ?: throw ApiException(HttpStatus.BAD_REQUEST, listOf("state is required"))
        val attempt = repository.mobileAttempt(state)
            ?: throw ApiException(HttpStatus.BAD_REQUEST, listOf("unknown login state"))
        repository.deleteMobileAttempt(state)
        if (attempt.expiresAt <= nowSeconds()) {
            throw ApiException(HttpStatus.BAD_REQUEST, listOf("login state expired"))
        }
        val signedIn = auth.signIn(request, code, attempt.codeVerifier)
        val handoff = randomToken()
        repository.insertMobileHandoff(
            codeHash = sha256Hex(handoff),
            userId = signedIn.user.id,
            workosSessionId = signedIn.workosSessionId,
            clientChallenge = attempt.clientChallenge,
            expiresAt = nowSeconds() + MOBILE_HANDOFF_TTL_SECONDS,
        )
        return "$MOBILE_RETURN_URL?code=${URLEncoder.encode(handoff, Charsets.UTF_8)}"
    }

    suspend fun token(request: MobileTokenRequest): MobileTokenResponse {
        val codeHash = sha256Hex(request.code)
        val handoff = repository.mobileHandoff(codeHash)
        if (handoff != null) repository.deleteMobileHandoff(codeHash)
        handoffProblem(handoff, request.codeVerifier, nowSeconds())?.let {
            throw ApiException(HttpStatus.BAD_REQUEST, listOf(it))
        }
        val session = auth.startSession(handoff!!.userId, handoff.workosSessionId)
        return MobileTokenResponse(session.token, session.expiresAt)
    }

    suspend fun logout(request: HttpRequest<*>) {
        val token = bearerToken(request.headers[HttpHeaders.AUTHORIZATION]) ?: throw loginRequired()
        val tokenHash = sha256Hex(token)
        val session = repository.session(tokenHash) ?: throw loginRequired()
        repository.deleteSession(tokenHash)
        val sid = session.workosSessionId ?: return
        // Best effort: the local session is already gone, so a WorkOS failure does not fail the logout.
        try {
            workos?.revokeSession(sid)
        } catch (_: WorkOsException) {
        }
    }
}
