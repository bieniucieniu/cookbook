package com.bieniucieniu.cookbook.features.auth

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

private val secureRandom = SecureRandom()
private val base64UrlEncoder = Base64.getUrlEncoder().withoutPadding()
private val base64UrlDecoder = Base64.getUrlDecoder()

fun randomBytes(count: Int): ByteArray = ByteArray(count).also(secureRandom::nextBytes)

/** 32 random bytes as base64url: session tokens, OAuth state, and mobile handoff codes. */
fun randomToken(bytes: Int = 32): String = base64Url(randomBytes(bytes))

fun base64Url(bytes: ByteArray): String = base64UrlEncoder.encodeToString(bytes)

/** Throws [IllegalArgumentException] on input that is not base64url. Padding is optional. */
fun base64UrlDecode(text: String): ByteArray = base64UrlDecoder.decode(text.trimEnd('='))

fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

fun sha256Hex(text: String): String = sha256(text.encodeToByteArray()).toHexString()

/** RFC 7636 S256 challenge of a code verifier. */
fun pkceS256(verifier: String): String = base64Url(sha256(verifier.encodeToByteArray()))

fun secureEquals(left: String, right: String): Boolean =
    MessageDigest.isEqual(left.encodeToByteArray(), right.encodeToByteArray())

/** `sid` claim of a WorkOS access token, read without verifying it (it came straight from WorkOS over TLS). */
fun sessionIdFromAccessToken(accessToken: String): String? = try {
    val payload = accessToken.split('.').getOrNull(1) ?: return null
    val text = base64UrlDecode(payload).decodeToString()
    Regex("\"sid\"\\s*:\\s*\"([^\"]*)\"").find(text)?.groupValues?.get(1)
} catch (_: IllegalArgumentException) {
    null
}

private val bearerPattern = Regex("^([A-Za-z0-9!#$%&'*+.^_`|~-]+)\\s+([A-Za-z0-9._~+/-]+=*)\\s*$")

/** The token of an `Authorization: Bearer <token>` header (scheme case-insensitive), or null. */
fun bearerToken(authorization: String?): String? {
    val match = bearerPattern.find(authorization?.trim() ?: return null) ?: return null
    if (!match.groupValues[1].equals("Bearer", ignoreCase = true)) return null
    return match.groupValues[2].ifBlank { null }
}
