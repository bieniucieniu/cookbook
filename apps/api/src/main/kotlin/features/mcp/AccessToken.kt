package com.bieniucieniu.cookbook.features.mcp

import com.bieniucieniu.cookbook.features.auth.base64UrlDecode as decodeBase64Url
import io.micronaut.json.JsonMapper
import io.micronaut.json.tree.JsonNode
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.math.BigInteger
import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.RSAPublicKeySpec

/** The claims the MCP route needs from a verified AuthKit access token. */
data class TokenClaims(val subject: String, val expiresAt: Long?)

/** A JWT split into its parts. Null when it is not three base64url segments with JSON header and payload. */
class Jwt(
    val header: JsonNode,
    val payload: JsonNode,
    val signedPart: ByteArray,
    val signature: ByteArray,
)

fun base64UrlDecode(value: String): ByteArray? = try {
    decodeBase64Url(value)
} catch (_: IllegalArgumentException) {
    null
}

fun parseJwt(json: JsonMapper, token: String): Jwt? {
    val parts = token.split('.')
    if (parts.size != 3 || parts.any { it.isEmpty() }) return null
    val header = base64UrlDecode(parts[0])?.let { jsonObject(json, it) } ?: return null
    val payload = base64UrlDecode(parts[1])?.let { jsonObject(json, it) } ?: return null
    val signature = base64UrlDecode(parts[2]) ?: return null
    return Jwt(header, payload, "${parts[0]}.${parts[1]}".encodeToByteArray(), signature)
}

private fun jsonObject(json: JsonMapper, bytes: ByteArray): JsonNode? = try {
    json.readValue(bytes, JsonNode::class.java)?.takeIf { it.isObject }
} catch (_: Exception) {
    null
}

/**
 * Claim checks on a token whose signature already passed: issuer is the AuthKit domain, the audience
 * holds this MCP resource, and it is inside its validity window (60 s leeway for clock skew).
 */
fun checkClaims(payload: JsonNode, issuer: String, resource: String, now: Long): TokenClaims? {
    if (payload.string("iss")?.trimEnd('/') != issuer.trimEnd('/')) return null
    val aud = payload.get("aud")
    val audiences = when {
        aud == null -> emptyList()
        aud.isArray -> aud.values().filter { it.isString }.map { it.stringValue }
        aud.isString -> listOf(aud.stringValue)
        else -> emptyList()
    }
    if (resource !in audiences) return null
    val leeway = 60L
    val exp = payload.long("exp")
    if (exp == null || exp + leeway <= now) return null
    val nbf = payload.long("nbf")
    if (nbf != null && nbf - leeway > now) return null
    val subject = payload.string("sub")?.takeIf { it.isNotBlank() } ?: return null
    return TokenClaims(subject, exp)
}

/** Turns one JWKS entry into a verifying key, or null when it is not an RS256 signing key. */
fun rsaKeyFromJwk(jwk: JsonNode): PublicKey? {
    if (jwk.string("kty") != "RSA") return null
    jwk.string("use")?.let { if (it != "sig") return null }
    jwk.string("alg")?.let { if (it != "RS256") return null }
    val modulus = jwk.string("n")?.let(::base64UrlDecode) ?: return null
    val exponent = jwk.string("e")?.let(::base64UrlDecode) ?: return null
    return try {
        // JWK integers are unsigned big-endian.
        KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(BigInteger(1, modulus), BigInteger(1, exponent)))
    } catch (_: Exception) {
        null
    }
}

fun verifyRs256(key: PublicKey, signedPart: ByteArray, signature: ByteArray): Boolean = try {
    Signature.getInstance("SHA256withRSA").run {
        initVerify(key)
        update(signedPart)
        verify(signature)
    }
} catch (_: Exception) {
    false
}

/**
 * Verifies AuthKit access tokens locally (docs/AGENTS.md, MCP). Keys come from the AuthKit JWKS,
 * cached by `kid`. An unknown `kid` refetches the set, at most once a minute, so key rotation works
 * without a restart and a stream of junk tokens cannot hammer AuthKit.
 */
class AccessTokenVerifier(
    private val json: JsonMapper,
    private val issuer: String,
    private val resource: String,
    private val fetchJwks: suspend () -> JsonNode?,
    private val now: () -> Long,
) {
    private val keys = mutableMapOf<String, PublicKey>()
    private var fetchedAt = Long.MIN_VALUE
    private val mutex = Mutex()

    suspend fun verify(token: String): TokenClaims? {
        val jwt = parseJwt(json, token) ?: return null
        if (jwt.header.string("alg") != "RS256") return null
        val kid = jwt.header.string("kid") ?: return null
        val key = key(kid) ?: return null
        if (!verifyRs256(key, jwt.signedPart, jwt.signature)) return null
        return checkClaims(jwt.payload, issuer, resource, now())
    }

    private suspend fun key(kid: String): PublicKey? = mutex.withLock {
        keys[kid]?.let { return@withLock it }
        val current = now()
        if (fetchedAt != Long.MIN_VALUE && current - fetchedAt < 60) return@withLock null
        fetchedAt = current
        val set = fetchJwks() ?: return@withLock null
        val fresh = mutableMapOf<String, PublicKey>()
        val entries = set.get("keys")?.takeIf { it.isArray }?.values()?.toList().orEmpty()
        for (jwk in entries) {
            if (!jwk.isObject) continue
            val id = jwk.string("kid") ?: continue
            rsaKeyFromJwk(jwk)?.let { fresh[id] = it }
        }
        if (fresh.isNotEmpty()) {
            keys.clear()
            keys.putAll(fresh)
        }
        keys[kid]
    }
}
