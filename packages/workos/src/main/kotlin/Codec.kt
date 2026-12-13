package com.bieniucieniu.cookbook.workos

import java.security.MessageDigest
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

fun interface SecureBytes {
    fun nextBytes(size: Int): ByteArray
}

private val base64UrlEncoder = Base64.getUrlEncoder().withoutPadding()
private val base64UrlDecoder = Base64.getUrlDecoder()

fun base64Url(bytes: ByteArray): String = base64UrlEncoder.encodeToString(bytes)

/** Padding is optional. */
fun base64UrlDecode(text: String): ByteArray = base64UrlDecoder.decode(text.trimEnd('='))

fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

fun sha256Hex(text: String): String = sha256(text.encodeToByteArray()).toHexString()

fun pkceS256(verifier: String): String = base64Url(sha256(verifier.encodeToByteArray()))

fun hmacSha256(key: ByteArray, message: ByteArray): ByteArray =
    Mac.getInstance("HmacSHA256").run {
        init(SecretKeySpec(key, "HmacSHA256"))
        doFinal(message)
    }

fun hmacSha256Hex(key: String, message: String): String =
    hmacSha256(key.encodeToByteArray(), message.encodeToByteArray()).toHexString()

/** Constant-time comparison. */
fun secureEquals(left: String, right: String): Boolean =
    MessageDigest.isEqual(left.encodeToByteArray(), right.encodeToByteArray())

private val sidClaim = Regex("\"sid\"\\s*:\\s*\"([^\"]*)\"")

/** `sid` claim of a WorkOS access token, read without verifying it (it came straight from WorkOS over TLS). */
fun sessionIdFromAccessToken(accessToken: String): String? = try {
    val payload = accessToken.split('.').getOrNull(1)
    payload?.let { sidClaim.find(base64UrlDecode(it).decodeToString())?.groupValues?.get(1) }
} catch (_: IllegalArgumentException) {
    null
}
