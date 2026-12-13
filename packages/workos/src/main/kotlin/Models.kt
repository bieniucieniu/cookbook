package com.bieniucieniu.cookbook.workos

import io.micronaut.json.tree.JsonNode
import io.micronaut.serde.annotation.Serdeable
import io.micronaut.serde.config.naming.SnakeCaseStrategy

// WorkOS JSON is snake_case; SnakeCaseStrategy maps it onto the camelCase properties.

enum class PaginationOrder(internal val query: String) {
    Asc("asc"),
    Desc("desc"),
    Normal("normal"),
}

@Serdeable(naming = SnakeCaseStrategy::class)
data class ListMetadata(
    val before: String? = null,
    val after: String? = null,
)

@Serdeable(naming = SnakeCaseStrategy::class)
data class Page<T>(
    val data: List<T> = emptyList(),
    val listMetadata: ListMetadata = ListMetadata(),
)

@Serdeable(naming = SnakeCaseStrategy::class)
data class User(
    val id: String,
    val email: String,
    val firstName: String? = null,
    val lastName: String? = null,
    val emailVerified: Boolean = false,
    val profilePictureUrl: String? = null,
    val externalId: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)

@Serdeable(naming = SnakeCaseStrategy::class)
data class Impersonator(
    val email: String,
    val reason: String? = null,
)

@Serdeable(naming = SnakeCaseStrategy::class)
data class AuthenticateResponse(
    val user: User,
    val organizationId: String? = null,
    val accessToken: String,
    val refreshToken: String,
    val authenticationMethod: String? = null,
    val impersonator: Impersonator? = null,
)

@Serdeable(naming = SnakeCaseStrategy::class)
data class Organization(
    val id: String,
    val name: String,
)

data class AuthorizationUrlOptions(
    val redirectUri: String,
    val clientId: String? = null,
    val state: String? = null,
    val provider: String? = "authkit",
    val codeChallenge: String? = null,
    val codeChallengeMethod: String? = null,
    val screenHint: String? = null,
    val loginHint: String? = null,
    val domainHint: String? = null,
    val organizationId: String? = null,
    val connectionId: String? = null,
    val prompt: String? = null,
    val invitationToken: String? = null,
    val maxAge: Int? = null,
    val providerScopes: List<String>? = null,
    val providerQueryParams: Map<String, String>? = null,
)

data class PkceAuthorizationUrl(
    val url: String,
    val codeVerifier: String,
    val codeChallenge: String,
    val state: String,
)

data class LogoutUrlOptions(
    val sessionId: String,
    val returnTo: String? = null,
)

typealias AuthKitAuthorizationUrlOptions = AuthorizationUrlOptions
typealias AuthKitLogoutUrlOptions = LogoutUrlOptions
typealias PKCEAuthorizationUrlResult = PkceAuthorizationUrl

@Serdeable(naming = SnakeCaseStrategy::class)
data class Role(
    val slug: String,
)

@Serdeable(naming = SnakeCaseStrategy::class)
data class OrganizationMembership(
    val id: String,
    val userId: String,
    val organizationId: String,
    val status: String,
    val role: Role? = null,
    val user: User? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)

@Serdeable(naming = SnakeCaseStrategy::class)
data class Invitation(
    val id: String,
    val email: String,
    val state: String? = null,
    val organizationId: String? = null,
    val expiresAt: String? = null,
    val token: String? = null,
    val acceptInvitationUrl: String? = null,
)

@Serdeable(naming = SnakeCaseStrategy::class)
data class MagicAuth(
    val id: String,
    val email: String? = null,
    val expiresAt: String? = null,
    val userId: String? = null,
)

@Serdeable(naming = SnakeCaseStrategy::class)
data class PasswordReset(
    val id: String,
    val email: String? = null,
    val expiresAt: String? = null,
    val passwordResetUrl: String? = null,
)

@Serdeable(naming = SnakeCaseStrategy::class)
data class ResetPasswordResponse(
    val user: User,
)

@Serdeable(naming = SnakeCaseStrategy::class)
data class Profile(
    val id: String,
    val email: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val organizationId: String? = null,
    val connectionId: String? = null,
    val connectionType: String? = null,
    val idpId: String? = null,
)

@Serdeable(naming = SnakeCaseStrategy::class)
data class ProfileAndToken(
    val accessToken: String,
    val profile: Profile,
)

data class SsoAuthorizationUrlOptions(
    val redirectUri: String,
    val clientId: String? = null,
    val state: String? = null,
    val organization: String? = null,
    val connection: String? = null,
    val provider: String? = null,
    val domain: String? = null,
    val domainHint: String? = null,
    val loginHint: String? = null,
)

@Serdeable(naming = SnakeCaseStrategy::class)
data class Event(
    val id: String,
    val event: String,
    val createdAt: String? = null,
    val data: JsonNode? = null,
)

data class AuditLogActor(
    val id: String,
    val type: String,
    val name: String? = null,
)

data class AuditLogTarget(
    val id: String,
    val type: String,
    val name: String? = null,
)

data class AuditLogContext(
    val location: String? = null,
    val userAgent: String? = null,
)

data class AuditLogEvent(
    val action: String,
    val occurredAt: String,
    val actor: AuditLogActor,
    val targets: List<AuditLogTarget>,
    val context: AuditLogContext = AuditLogContext(),
    val metadata: Map<String, String>? = null,
)
