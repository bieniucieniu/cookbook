package com.bieniucieniu.cookbook.features.photos

import io.micronaut.context.annotation.Factory
import io.micronaut.context.annotation.Value
import jakarta.inject.Singleton

data class S3Config(
    val endpoint: String,
    val bucket: String,
    val accessKey: String,
    val secretKey: String,
)

data class PhotoConfig(val maxBytes: Long) {
    companion object {
        const val DEFAULT_MAX_BYTES = 5_242_880L
    }
}

/** Built from `cookbook.s3.*` and `cookbook.photos.*` in application.properties (env: S3_*, PHOTO_MAX_BYTES). */
@Factory
class PhotoConfigFactory {
    @Singleton
    fun s3Config(
        @Value("\${cookbook.s3.endpoint}") endpoint: String,
        @Value("\${cookbook.s3.bucket}") bucket: String,
        @Value("\${cookbook.s3.access-key}") accessKey: String,
        @Value("\${cookbook.s3.secret-key}") secretKey: String,
    ): S3Config = S3Config(endpoint, bucket, accessKey, secretKey)

    @Singleton
    fun photoConfig(@Value("\${cookbook.photos.max-bytes}") maxBytes: String): PhotoConfig =
        PhotoConfig(maxBytes.toLongOrNull() ?: PhotoConfig.DEFAULT_MAX_BYTES)
}

private val imageTypes = setOf("image/jpeg", "image/png", "image/webp")

fun imageContentType(raw: String?): String? {
    val base = raw?.substringBefore(';')?.trim()?.lowercase() ?: return null
    return base.takeIf { it in imageTypes }
}

fun photoRejection(size: Int, contentType: String?, maxBytes: Long): String? {
    val type = imageContentType(contentType)
    if (type == null) return "photo must be jpeg, png, or webp"
    if (size <= 0) return "photo is empty"
    if (size.toLong() > maxBytes) return "photo is larger than $maxBytes bytes"
    return null
}
