package com.bieniucieniu.cookbook.features.auth

import com.bieniucieniu.cookbook.core.http.ApiException
import com.bieniucieniu.cookbook.core.http.workosNotConfigured
import com.bieniucieniu.cookbook.workos.sessionIdFromAccessToken
import com.bieniucieniu.cookbook.workos.sha256Hex
import io.micronaut.http.HttpHeaders
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpResponse
import io.micronaut.http.HttpStatus
import io.micronaut.serde.annotation.Serdeable
import io.micronaut.context.annotation.Context
import io.micronaut.context.annotation.Parallel
import java.net.URI

@Serdeable
data class MeResponse(
    val id: Long,
    val email: String,
    val firstName: String,
    val lastName: String,
)

internal data class SignedIn(val user: LocalUser, val workosSessionId: String?)

internal data class IssuedSession(val token: String, val expiresAt: Long)

@Context
@Parallel
class AuthService(
    private val config: AuthConfig,
    private val repository: AuthRepository,
    optionalWorkOS: OptionalWorkOS,
) {
    val workos: WorkOsAuth? = optionalWorkOS.client

    suspend fun loginUrl(): String {
        val client = workos ?: throw workosNotConfigured()
        val state = randomToken()
        val issued = client.authorizationUrlWithPkce(config.redirectUri, state)
        repository.insertAttempt(state, issued.codeVerifier, nowSeconds() + 600)
        return issued.url
    }

    suspend fun callback(request: HttpRequest<*>): HttpResponse<*> {
        workos ?: throw workosNotConfigured()
        val code = request.parameters["code"]
            ?: throw ApiException(HttpStatus.BAD_REQUEST, listOf("code is required"))
        val state = request.parameters["state"]
            ?: throw ApiException(HttpStatus.BAD_REQUEST, listOf("state is required"))
        val attempt = repository.attempt(state)
            ?: throw ApiException(HttpStatus.BAD_REQUEST, listOf("unknown login state"))
        repository.deleteAttempt(state)
        if (attempt.expiresAt <= nowSeconds()) {
            throw ApiException(HttpStatus.BAD_REQUEST, listOf("login state expired"))
        }
        val signedIn = signIn(request, code, attempt.codeVerifier)
        val session = startSession(signedIn.user.id, signedIn.workosSessionId)
        return HttpResponse.redirect<Any>(URI.create("/")).cookie(sessionCookie(session.token, config.sessionTtlSeconds))
    }

    /** Exchanges an AuthKit code (server-side PKCE) and upserts the local user. Shared by web and mobile. */
    internal suspend fun signIn(request: HttpRequest<*>, code: String, codeVerifier: String): SignedIn {
        val client = workos ?: throw workosNotConfigured()
        val authenticated = try {
            client.authenticateWithCode(
                code = code,
                codeVerifier = codeVerifier,
                ipAddress = request.remoteAddress.address?.hostAddress,
                userAgent = request.headers[HttpHeaders.USER_AGENT],
            )
        } catch (error: WorkOsException) {
            val status = when (error.status) {
                in 400..499 -> HttpStatus.valueOf(error.status)
                else -> HttpStatus.BAD_GATEWAY
            }
            throw ApiException(status, listOf(error.message ?: "workos authentication failed"))
        }
        val user = repository.upsertUser(
            workosUserId = authenticated.user.id,
            email = authenticated.user.email,
            firstName = authenticated.user.firstName.orEmpty(),
            lastName = authenticated.user.lastName.orEmpty(),
        )
        return SignedIn(user, sessionIdFromAccessToken(authenticated.accessToken))
    }

    /** Creates a session row and returns the raw token. Only its hash is stored. */
    internal suspend fun startSession(userId: Long, workosSessionId: String?): IssuedSession {
        workos ?: throw workosNotConfigured()
        val token = randomToken()
        val expiresAt = nowSeconds() + config.sessionTtlSeconds
        repository.insertSession(
            userId = userId,
            tokenHash = sha256Hex(token),
            workosSessionId = workosSessionId,
            expiresAt = expiresAt,
        )
        return IssuedSession(token, expiresAt)
    }

    suspend fun me(actor: Actor?): MeResponse {
        val current = actor ?: throw loginRequired()
        val user = repository.userById(current.userId) ?: throw loginRequired()
        return MeResponse(user.id, user.email, user.firstName, user.lastName)
    }

    suspend fun logout(request: HttpRequest<*>): HttpResponse<*> {
        val token = request.cookies.findCookie(SESSION_COOKIE).map { it.value }.orElse(null)
        val tokenHash = token?.let(::sha256Hex)
        val session = tokenHash?.let { repository.session(it) }
        if (tokenHash != null) repository.deleteSession(tokenHash)
        val sid = session?.workosSessionId
        val client = workos
        val target = if (sid != null && client != null) client.logoutUrl(sid, config.logoutReturnTo) else "/"
        return HttpResponse.redirect<Any>(URI.create(target)).cookie(clearSessionCookie())
    }
}
