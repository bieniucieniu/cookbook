package com.bieniucieniu.cookbook.features.auth

import com.bieniucieniu.cookbook.workos.base64Url
import java.security.SecureRandom

private val secureRandom = SecureRandom()

fun randomBytes(count: Int): ByteArray = ByteArray(count).also(secureRandom::nextBytes)

/** 32 random bytes as base64url: session tokens, OAuth state, and mobile handoff codes. */
fun randomToken(bytes: Int = 32): String = base64Url(randomBytes(bytes))

private val bearerPattern = Regex("^([A-Za-z0-9!#$%&'*+.^_`|~-]+)\\s+([A-Za-z0-9._~+/-]+=*)\\s*$")

/** The token of an `Authorization: Bearer <token>` header (scheme case-insensitive), or null. */
fun bearerToken(authorization: String?): String? {
    val match = bearerPattern.find(authorization?.trim() ?: return null) ?: return null
    if (!match.groupValues[1].equals("Bearer", ignoreCase = true)) return null
    return match.groupValues[2].ifBlank { null }
}
