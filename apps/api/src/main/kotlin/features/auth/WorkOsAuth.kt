package com.bieniucieniu.cookbook.features.auth

import com.bieniucieniu.cookbook.workos.AuthorizationUrlOptions
import com.bieniucieniu.cookbook.workos.LogoutUrlOptions
import com.bieniucieniu.cookbook.workos.User
import com.bieniucieniu.cookbook.workos.WorkOS
import com.bieniucieniu.cookbook.workos.WorkOSException
import io.micronaut.context.annotation.Context
import io.micronaut.context.annotation.Factory
import io.micronaut.context.annotation.Parallel
import io.micronaut.http.client.HttpClient
import io.micronaut.json.JsonMapper

data class RemoteUser(val id: String, val email: String, val firstName: String?, val lastName: String?)

data class Authenticated(val user: RemoteUser, val accessToken: String)

data class PkceAuthorizationUrl(val url: String, val codeVerifier: String)

/** A WorkOS API error. [status] is the HTTP status, or 0 when the request never got an answer. */
class WorkOsException(val status: Int, message: String?) : RuntimeException(message)

/** The slice of the WorkOS client (`packages/workos`) the API uses, so services and tests depend on this and not on the SDK. */
interface WorkOsAuth {
    /** AuthKit login URL with a server-side PKCE pair. Keep [PkceAuthorizationUrl.codeVerifier] for the callback. */
    fun authorizationUrlWithPkce(redirectUri: String, state: String): PkceAuthorizationUrl

    suspend fun authenticateWithCode(code: String, codeVerifier: String, ipAddress: String?, userAgent: String?): Authenticated

    fun logoutUrl(sessionId: String, returnTo: String): String

    suspend fun revokeSession(sessionId: String)

    suspend fun user(id: String): RemoteUser
}

/** The WorkOS client when WORKOS_CLIENT_ID and WORKOS_API_KEY are set, otherwise null (auth routes answer 503). */
open class OptionalWorkOS(open val client: WorkOsAuth?)

class LibWorkOsAuth(private val workos: WorkOS) : WorkOsAuth {
    override fun authorizationUrlWithPkce(redirectUri: String, state: String): PkceAuthorizationUrl {
        val issued = workos.userManagement.getAuthorizationUrlWithPKCE(
            AuthorizationUrlOptions(redirectUri = redirectUri, state = state, provider = "authkit"),
        )
        return PkceAuthorizationUrl(issued.url, issued.codeVerifier)
    }

    override suspend fun authenticateWithCode(
        code: String,
        codeVerifier: String,
        ipAddress: String?,
        userAgent: String?,
    ): Authenticated = sdk {
        val response = workos.userManagement.authenticateWithCode(
            code = code,
            codeVerifier = codeVerifier,
            ipAddress = ipAddress,
            userAgent = userAgent,
        )
        Authenticated(response.user.toRemote(), response.accessToken)
    }

    override fun logoutUrl(sessionId: String, returnTo: String): String =
        workos.userManagement.getLogoutUrl(LogoutUrlOptions(sessionId = sessionId, returnTo = returnTo))

    override suspend fun revokeSession(sessionId: String) {
        sdk { workos.userManagement.revokeSession(sessionId) }
    }

    override suspend fun user(id: String): RemoteUser = sdk { workos.userManagement.get(id).toRemote() }

    private fun User.toRemote() = RemoteUser(id, email, firstName, lastName)

    private inline fun <T> sdk(block: () -> T): T = try {
        block()
    } catch (error: WorkOSException) {
        throw WorkOsException(error.status, error.message)
    }
}

@Factory
class WorkOsFactory {
    @Context
    @Parallel
    fun optionalWorkOS(config: AuthConfig, httpClient: HttpClient, json: JsonMapper): OptionalWorkOS {
        if (!config.configured) return OptionalWorkOS(null)
        val workos = WorkOS(
            apiKey = config.apiKey!!,
            clientId = config.clientId,
            httpClient = httpClient,
            json = json,
            apiBaseUrl = config.apiBaseUrl.trimEnd('/'),
        )
        return OptionalWorkOS(LibWorkOsAuth(workos))
    }
}
