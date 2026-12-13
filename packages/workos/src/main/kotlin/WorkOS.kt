package com.bieniucieniu.cookbook.workos

import io.micronaut.http.client.HttpClient
import io.micronaut.http.uri.UriBuilder
import io.micronaut.json.JsonMapper
import java.security.SecureRandom

/**
 * Stand-in for the official `com.workos.WorkOS` client, built on Micronaut's HTTP client and Serde so it runs
 * in a GraalVM native image without reflection metadata (the official SDK reads JSON through kotlin-reflect).
 *
 * Takes a caller-owned [HttpClient] (absolute URLs, e.g. Micronaut's default client) and [JsonMapper], and keeps
 * the SDK's service and method names for the AuthKit, organization, SSO, event, audit-log and webhook calls.
 * Methods are suspend; there is no blocking twin and no `*Suspend` suffix.
 */
class WorkOS(
    val apiKey: String? = null,
    val clientId: String? = null,
    httpClient: HttpClient,
    json: JsonMapper,
    val apiBaseUrl: String = "https://api.workos.com",
    private val secureBytes: SecureBytes = SecureBytes { size -> ByteArray(size).also(random::nextBytes) },
) {
    init {
        require(!apiKey.isNullOrBlank() || !clientId.isNullOrBlank()) { "WorkOS requires an apiKey or a clientId" }
    }

    internal val http = WorkOsHttp(apiBaseUrl, httpClient, json, apiKey)

    val userManagement: UserManagement = UserManagement(this)
    val organizations: Organizations = Organizations(this)
    val organizationMembership: OrganizationMembershipService = OrganizationMembershipService(this)
    val sso: Sso = Sso(this)
    val events: Events = Events(this)
    val auditLogs: AuditLogs = AuditLogs(this)

    fun randomToken(bytes: Int = 32): String = base64Url(secureBytes.nextBytes(bytes))

    internal fun requireClientId(): String =
        clientId?.takeIf { it.isNotBlank() } ?: throw IllegalStateException("WorkOS clientId is required")

    internal fun requireApiKey(method: String) {
        if (apiKey.isNullOrBlank()) throw ApiKeyRequiredException(method)
    }

    internal fun browserUrl(path: String, query: Map<String, String?>): String {
        val builder = UriBuilder.of(apiBaseUrl.trimEnd('/') + path)
        query.forEach { (name, value) -> if (!value.isNullOrEmpty()) builder.queryParam(name, value) }
        return builder.toString()
    }

    private companion object {
        val random = SecureRandom()
    }
}
