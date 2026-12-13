package com.bieniucieniu.cookbook.workos

import io.micronaut.json.JsonMapper
import io.micronaut.json.tree.JsonNode

/**
 * Same job as `com.workos.webhooks.Webhook`: check the `WorkOS-Signature`
 * header and return the event JSON. Issued signatures are `t=<seconds>, v1=<hex>`.
 */
class Webhook(private val json: JsonMapper) {
    fun constructEvent(
        payload: String,
        signatureHeader: String,
        secret: String,
        toleranceSeconds: Long = 180,
        nowSeconds: Long = System.currentTimeMillis() / 1000,
    ): JsonNode {
        val parts = signatureHeader.split(',').map { it.trim() }
        val timestamp = parts.firstOrNull { it.startsWith("t=") }?.removePrefix("t=")?.toLongOrNull()
            ?: throw SignatureVerificationException("WorkOS signature is missing a timestamp")
        if (Math.abs(nowSeconds - timestamp) > toleranceSeconds) {
            throw SignatureVerificationException("WorkOS signature timestamp is outside the tolerance")
        }
        val expected = hmacSha256Hex(secret, "$timestamp.$payload")
        val signatures = parts.filter { it.startsWith("v1=") }.map { it.removePrefix("v1=") }
        if (signatures.none { secureEquals(it, expected) }) {
            throw SignatureVerificationException("WorkOS signature does not match")
        }
        val event = try {
            json.readValue(payload, JsonNode::class.java)
        } catch (_: Exception) {
            null
        }
        return event?.takeIf { it.isObject }
            ?: throw SignatureVerificationException("WorkOS webhook payload is not an object")
    }
}
