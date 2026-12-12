package com.bieniucieniu.cookbook.features.auth

import io.micronaut.context.annotation.Factory
import io.micronaut.context.annotation.Value
import jakarta.inject.Singleton

data class AuthConfig(
    val clientId: String?,
    val apiKey: String?,
    val redirectUri: String,
    val mobileRedirectUri: String,
    val logoutReturnTo: String,
    val apiBaseUrl: String,
    val sessionTtlSeconds: Long,
    val agentToken: String?,
    val authKitDomain: String?,
    val mcpResourceUrl: String,
) {
    val configured: Boolean
        get() = !clientId.isNullOrBlank() && !apiKey.isNullOrBlank()

    val mcpConfigured: Boolean
        get() = configured && !authKitDomain.isNullOrBlank()
}

/** Built from `cookbook.auth.*` in application.properties (env: WORKOS_*, AGENT_TOKEN, MCP_RESOURCE_URL, …). */
@Factory
class AuthConfigFactory {
    @Singleton
    fun authConfig(
        @Value("\${cookbook.auth.client-id}") clientId: String,
        @Value("\${cookbook.auth.api-key}") apiKey: String,
        @Value("\${cookbook.auth.redirect-uri}") redirectUri: String,
        @Value("\${cookbook.auth.mobile-redirect-uri}") mobileRedirectUri: String,
        @Value("\${cookbook.auth.logout-return-to}") logoutReturnTo: String,
        @Value("\${cookbook.auth.api-base-url}") apiBaseUrl: String,
        @Value("\${cookbook.auth.session-ttl-seconds}") sessionTtlSeconds: String,
        @Value("\${cookbook.auth.agent-token}") agentToken: String,
        @Value("\${cookbook.auth.authkit-domain}") authKitDomain: String,
        @Value("\${cookbook.auth.mcp-resource-url}") mcpResourceUrl: String,
    ): AuthConfig = AuthConfig(
        clientId = clientId.ifBlank { null },
        apiKey = apiKey.ifBlank { null },
        redirectUri = redirectUri,
        mobileRedirectUri = mobileRedirectUri,
        logoutReturnTo = logoutReturnTo,
        apiBaseUrl = apiBaseUrl,
        sessionTtlSeconds = sessionTtlSeconds.toLongOrNull() ?: 604800L,
        agentToken = agentToken.ifBlank { null },
        authKitDomain = authKitDomain.ifBlank { null }?.trimEnd('/'),
        mcpResourceUrl = mcpResourceUrl.trimEnd('/'),
    )
}
