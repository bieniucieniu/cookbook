package com.bieniucieniu.cookbook.features.photos

import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** AWS Signature Version 4, header form, for S3 requests without a query string. */
object SigV4 {
    private const val ALGORITHM = "AWS4-HMAC-SHA256"
    private val amzDateFormat = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)

    /** `x-amz-date` value, e.g. `20130524T000000Z`. */
    fun amzDate(now: Instant): String = amzDateFormat.format(now)

    fun sha256Hex(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).toHexString()

    /**
     * The `Authorization` header value. [path] is already URI-encoded. [headers] are the signed headers and must
     * include `host`, `x-amz-date` and `x-amz-content-sha256`; [payloadHash] is the last one's value.
     */
    fun authorization(
        method: String,
        path: String,
        headers: Map<String, String>,
        payloadHash: String,
        amzDate: String,
        region: String,
        accessKey: String,
        secretKey: String,
        service: String = "s3",
    ): String {
        val canonical = headers.entries
            .map { it.key.lowercase() to it.value.trim().replace(Regex("\\s+"), " ") }
            .sortedBy { it.first }
        val signedHeaders = canonical.joinToString(";") { it.first }
        val canonicalRequest = listOf(
            method,
            path,
            "",
            canonical.joinToString("") { "${it.first}:${it.second}\n" },
            signedHeaders,
            payloadHash,
        ).joinToString("\n")
        val date = amzDate.substring(0, 8)
        val scope = "$date/$region/$service/aws4_request"
        val stringToSign = "$ALGORITHM\n$amzDate\n$scope\n${sha256Hex(canonicalRequest.toByteArray())}"
        val signingKey = listOf(date, region, service, "aws4_request")
            .fold("AWS4$secretKey".toByteArray()) { key, part -> hmac(key, part) }
        val signature = hmac(signingKey, stringToSign).toHexString()
        return "$ALGORITHM Credential=$accessKey/$scope, SignedHeaders=$signedHeaders, Signature=$signature"
    }

    /** One path segment encoded as SigV4 wants: RFC 3986 unreserved characters stay, the rest is %XX. */
    fun encodeSegment(segment: String): String = buildString {
        for (byte in segment.toByteArray()) {
            val c = byte.toInt().toChar()
            if (c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c in "-._~") append(c)
            else append('%').append("%02X".format(byte.toInt() and 0xFF))
        }
    }

    private fun hmac(key: ByteArray, data: String): ByteArray =
        Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(data.toByteArray())
}
