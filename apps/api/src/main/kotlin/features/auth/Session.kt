package com.bieniucieniu.cookbook.features.auth

import com.bieniucieniu.cookbook.core.http.ApiException
import com.bieniucieniu.cookbook.workos.secureEquals
import com.bieniucieniu.cookbook.workos.sha256Hex
import io.micronaut.http.HttpHeaders
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpStatus
import io.micronaut.http.cookie.Cookie
import io.micronaut.http.cookie.SameSite
import jakarta.inject.Singleton
import java.time.Duration

const val SESSION_COOKIE = "cookbook_session"
const val AGENT_EMAIL = "agent@localhost"

fun bearerMatches(authorization: String, agentToken: String?): Boolean {
    if (agentToken.isNullOrBlank()) return false
    val token = bearerToken(authorization) ?: return false
    return secureEquals(token, agentToken)
}

data class Actor(val userId: Long)

/** Who sent a request: the `AGENT_TOKEN` bearer, a mobile bearer session, or the web session cookie. */
fun interface SessionReader {
    suspend fun actor(request: HttpRequest<*>): Actor?
}

fun Actor?.orLoginRequired(): Actor = this ?: throw loginRequired()

fun loginRequired(): ApiException = ApiException(HttpStatus.UNAUTHORIZED, listOf("login required"))

@Singleton
class SessionService(
    private val repository: AuthRepository,
    private val config: AuthConfig,
) : SessionReader {
    /** The `agent_local` user id, looked up once it exists (`seed` creates it). */
    @Volatile
    private var agentUserId: Long? = null

    override suspend fun actor(request: HttpRequest<*>): Actor? {
        val authorization = request.headers[HttpHeaders.AUTHORIZATION]
        if (authorization != null) {
            if (bearerMatches(authorization, config.agentToken)) {
                val id = agentUserId ?: repository.userByEmail(AGENT_EMAIL)?.id?.also { agentUserId = it } ?: return null
                return Actor(id)
            }
            // Mobile sends its session token as a bearer. A header that is not a known session stays anonymous
            // and does not fall back to the cookie.
            return bearerToken(authorization)?.let { sessionActor(it) }
        }
        val token = request.cookies.findCookie(SESSION_COOKIE).map { it.value }.orElse(null) ?: return null
        return sessionActor(token)
    }

    private suspend fun sessionActor(token: String): Actor? {
        val tokenHash = sha256Hex(token)
        val session = repository.session(tokenHash) ?: return null
        if (session.expiresAt <= nowSeconds()) {
            repository.deleteSession(tokenHash)
            return null
        }
        return Actor(session.userId)
    }
}

fun nowSeconds(): Long = System.currentTimeMillis() / 1000

fun sessionCookie(token: String, maxAgeSeconds: Long): Cookie =
    Cookie.of(SESSION_COOKIE, token)
        .maxAge(Duration.ofSeconds(maxAgeSeconds))
        .path("/")
        .httpOnly(true)
        .secure(false)
        .sameSite(SameSite.Lax)

fun clearSessionCookie(): Cookie =
    Cookie.of(SESSION_COOKIE, "")
        .maxAge(Duration.ZERO)
        .path("/")
        .httpOnly(true)
        .sameSite(SameSite.Lax)
