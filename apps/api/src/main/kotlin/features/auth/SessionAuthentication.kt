package com.bieniucieniu.cookbook.features.auth

import com.bieniucieniu.cookbook.app.ApiVersion
import com.bieniucieniu.cookbook.core.http.ErrorBody
import io.micronaut.context.annotation.Replaces
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpResponse
import io.micronaut.http.HttpStatus
import io.micronaut.http.MutableHttpResponse
import io.micronaut.http.annotation.Produces
import io.micronaut.http.server.exceptions.ExceptionHandler
import io.micronaut.security.authentication.AuthorizationException
import io.micronaut.security.authentication.DefaultAuthorizationExceptionHandler
import io.micronaut.security.authentication.Authentication
import io.micronaut.security.filters.AuthenticationFetcher
import jakarta.inject.Singleton
import kotlinx.coroutines.reactor.mono
import org.reactivestreams.Publisher
import reactor.core.publisher.Mono

private const val USER_ID = "userId"

/**
 * Feeds micronaut-security from [SessionReader]. Every route is anonymous-allowed; services decide
 * 401/403/404 from the [Actor] (docs/AGENTS.md). MCP has its own AuthKit token gate, so it is skipped here.
 */
@Singleton
class SessionAuthenticationFetcher(private val sessions: SessionReader) : AuthenticationFetcher<HttpRequest<*>> {
    override fun fetchAuthentication(request: HttpRequest<*>): Publisher<Authentication> {
        val path = request.path
        if (path.startsWith("${ApiVersion.V1}/mcp") || path.startsWith("/.well-known/") || path == "${ApiVersion.V1}/health") {
            return Mono.empty()
        }
        return mono {
            sessions.actor(request)?.let { Authentication.build(it.userId.toString(), mapOf(USER_ID to it.userId)) }
        }
    }
}

/** The signed-in [Actor], or null for an anonymous request. */
fun Authentication?.actor(): Actor? = this?.name?.toLongOrNull()?.let(::Actor)

/** `@Secured(IS_AUTHENTICATED)` rejections use the API's error body instead of micronaut-security's default. */
@Produces
@Singleton
@Replaces(DefaultAuthorizationExceptionHandler::class)
class AuthorizationErrorHandler : ExceptionHandler<AuthorizationException, MutableHttpResponse<*>> {
    override fun handle(request: HttpRequest<*>, exception: AuthorizationException): MutableHttpResponse<*> =
        if (exception.isForbidden) {
            HttpResponse.status<ErrorBody>(HttpStatus.FORBIDDEN).body(ErrorBody(listOf("forbidden")))
        } else {
            HttpResponse.status<ErrorBody>(HttpStatus.UNAUTHORIZED).body(ErrorBody(listOf("login required")))
        }
}
