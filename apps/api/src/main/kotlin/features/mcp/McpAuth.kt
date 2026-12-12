package com.bieniucieniu.cookbook.features.mcp

import com.bieniucieniu.cookbook.features.auth.Actor
import com.bieniucieniu.cookbook.features.auth.AuthConfig
import com.bieniucieniu.cookbook.features.auth.AuthRepository
import com.bieniucieniu.cookbook.features.auth.OptionalWorkOS
import com.bieniucieniu.cookbook.features.auth.WorkOsAuth
import com.bieniucieniu.cookbook.features.auth.bearerToken
import com.bieniucieniu.cookbook.features.auth.nowSeconds
import com.bieniucieniu.cookbook.features.auth.sha256Hex
import io.micronaut.http.HttpRequest
import io.micronaut.http.client.HttpClient
import io.micronaut.json.JsonMapper
import io.micronaut.json.tree.JsonNode
import jakarta.inject.Singleton
import kotlinx.coroutines.reactive.awaitSingle
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.net.URI

fun interface McpAccounts {
    suspend fun account(workosUserId: String, email: String, firstName: String, lastName: String): Actor
}

@Singleton
class UserMcpAccounts(private val users: AuthRepository) : McpAccounts {
    override suspend fun account(workosUserId: String, email: String, firstName: String, lastName: String): Actor =
        Actor(users.upsertUser(workosUserId, email, firstName, lastName).id)
}

/** Fetches a URL's body, or null on any failure or non-2xx answer. */
fun interface McpHttp {
    suspend fun text(url: String): String?
}

@Singleton
class ClientMcpHttp(private val client: HttpClient) : McpHttp {
    override suspend fun text(url: String): String? = try {
        val response = client.exchange(HttpRequest.GET<Any>(url), String::class.java).awaitSingle()
        response.body()?.takeIf { response.status.code in 200..299 && it.isNotBlank() }
    } catch (_: Exception) {
        null
    }
}

sealed interface McpGate {
    data class Ready(val actor: Actor) : McpGate
    data object Unconfigured : McpGate
    data object Denied : McpGate
}

@Singleton
class McpAuth(
    private val config: AuthConfig,
    private val http: McpHttp,
    optionalWorkOS: OptionalWorkOS,
    private val accounts: McpAccounts,
    private val json: JsonMapper,
) {
    private val workos: WorkOsAuth? = optionalWorkOS.client
    private val cache = mutableMapOf<String, Cached>()
    private val mutex = Mutex()
    private val verifier: AccessTokenVerifier? = config.authKitDomain?.let { domain ->
        AccessTokenVerifier(
            json = json,
            issuer = domain,
            resource = config.mcpResourceUrl,
            fetchJwks = { fetchJwks(domain) },
            now = ::nowSeconds,
        )
    }

    fun challenge(): String {
        val metadata = "${resourceOrigin(config.mcpResourceUrl)}/.well-known/oauth-protected-resource"
        return listOf(
            "Bearer error=\"unauthorized\"",
            "error_description=\"Authorization needed\"",
            "resource_metadata=\"$metadata\"",
        ).joinToString(", ")
    }

    fun protectedResource(): JsonNode = buildJsonObject {
        put("resource", config.mcpResourceUrl)
        put("authorization_servers", buildJsonArray { add(config.authKitDomain.orEmpty()) })
        put("bearer_methods_supported", buildJsonArray { add("header") })
    }

    suspend fun authorizationServerMetadata(): String? {
        val domain = config.authKitDomain ?: return null
        return http.text("$domain/.well-known/oauth-authorization-server")
    }

    suspend fun gate(authorization: String?): McpGate {
        val client = workos
        if (!config.mcpConfigured || client == null) return McpGate.Unconfigured
        val token = bearerToken(authorization) ?: return McpGate.Denied
        cached(token)?.let { return McpGate.Ready(it) }
        // AuthKit access tokens are RS256 JWTs. Verify them against the JWKS, not by introspection:
        // introspection needs a Connect application's credentials, not the environment API key.
        val claims = verifier?.verify(token) ?: return McpGate.Denied
        val remote = try {
            client.user(claims.subject)
        } catch (_: Exception) {
            return McpGate.Denied
        }
        val actor = accounts.account(
            workosUserId = remote.id,
            email = remote.email,
            firstName = remote.firstName.orEmpty(),
            lastName = remote.lastName.orEmpty(),
        )
        remember(token, actor, claims.expiresAt ?: (nowSeconds() + 60))
        return McpGate.Ready(actor)
    }

    private suspend fun cached(token: String): Actor? {
        val now = nowSeconds()
        return mutex.withLock { cache[sha256Hex(token)]?.takeIf { it.exp > now }?.actor }
    }

    private suspend fun remember(token: String, actor: Actor, exp: Long) {
        val now = nowSeconds()
        mutex.withLock {
            cache[sha256Hex(token)] = Cached(actor, exp)
            cache.entries.removeIf { it.value.exp <= now }
        }
    }

    private suspend fun fetchJwks(domain: String): JsonNode? {
        val text = http.text("${domain.trimEnd('/')}/oauth2/jwks") ?: return null
        return try {
            json.readValue(text, JsonNode::class.java)?.takeIf { it.isObject }
        } catch (_: Exception) {
            null
        }
    }

    private data class Cached(val actor: Actor, val exp: Long)
}

/** `scheme://host[:port]` of the resource URL. */
fun resourceOrigin(resourceUrl: String): String {
    val uri = URI(resourceUrl)
    val port = if (uri.port == -1) "" else ":${uri.port}"
    return "${uri.scheme}://${uri.host}$port"
}

/** Path of the resource URL with a leading slash, or null when the resource sits at the origin root. */
fun resourcePath(resourceUrl: String): String? =
    URI(resourceUrl).rawPath.orEmpty().trimEnd('/').ifEmpty { null }
