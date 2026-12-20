package com.bieniucieniu.cookbook.features.photos

import aws.sdk.kotlin.runtime.auth.credentials.StaticCredentialsProvider
import aws.sdk.kotlin.services.s3.S3Client
import aws.sdk.kotlin.services.s3.model.DeleteObjectRequest
import aws.sdk.kotlin.services.s3.model.GetObjectRequest
import aws.sdk.kotlin.services.s3.model.NoSuchKey
import aws.sdk.kotlin.services.s3.model.PutObjectRequest
import aws.smithy.kotlin.runtime.client.config.RequestHttpChecksumConfig
import aws.smithy.kotlin.runtime.client.config.ResponseHttpChecksumConfig
import aws.smithy.kotlin.runtime.content.ByteStream
import aws.smithy.kotlin.runtime.content.toByteArray
import aws.smithy.kotlin.runtime.net.url.Url
import io.micronaut.context.annotation.Bean
import com.bieniucieniu.cookbook.core.http.ApiException
import io.micronaut.context.annotation.Context
import io.micronaut.context.annotation.Factory
import io.micronaut.context.annotation.Parallel
import io.micronaut.http.HttpStatus
import jakarta.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException

/** The object store failed (not a missing key): a 502 on REST routes and MCP tools alike. */
class StorageException(cause: Throwable) : ApiException(HttpStatus.BAD_GATEWAY, listOf("photo storage failed"), cause)

/** Photo bytes in the `cookbook` bucket, keyed `photos/{storageKey}`. */
interface PhotoStorage {
    suspend fun put(key: String, bytes: ByteArray, contentType: String)

    /** Null when the object does not exist. */
    suspend fun get(key: String): ByteArray?

    /** A missing object is not an error. */
    suspend fun delete(key: String)
}

@Factory
class S3ClientFactory {
    /** Path-style requests against SeaweedFS. Checksums only when an operation requires them; SeaweedFS rejects some. */
    @Context
    @Parallel
    @Bean(preDestroy = "close")
    fun s3Client(config: S3Config): S3Client = S3Client {
        region = "us-east-1"
        endpointUrl = Url.parse(config.endpoint)
        forcePathStyle = true
        credentialsProvider = StaticCredentialsProvider {
            accessKeyId = config.accessKey
            secretAccessKey = config.secretKey
        }
        requestChecksumCalculation = RequestHttpChecksumConfig.WHEN_REQUIRED
        responseChecksumValidation = ResponseHttpChecksumConfig.WHEN_REQUIRED
    }
}

@Singleton
class S3PhotoStorage(private val client: S3Client, private val config: S3Config) : PhotoStorage {
    override suspend fun put(key: String, bytes: ByteArray, contentType: String) {
        storage {
            client.putObject(
                PutObjectRequest {
                    bucket = config.bucket
                    this.key = key
                    body = ByteStream.fromBytes(bytes)
                    this.contentType = contentType
                },
            )
        }
    }

    override suspend fun get(key: String): ByteArray? = storage {
        try {
            client.getObject(
                GetObjectRequest {
                    bucket = config.bucket
                    this.key = key
                },
            ) { response -> response.body?.toByteArray() ?: ByteArray(0) }
        } catch (_: NoSuchKey) {
            null
        }
    }

    override suspend fun delete(key: String) {
        storage {
            try {
                client.deleteObject(
                    DeleteObjectRequest {
                        bucket = config.bucket
                        this.key = key
                    },
                )
            } catch (_: NoSuchKey) {
            }
        }
    }

    private inline fun <T> storage(block: () -> T): T = try {
        block()
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        throw StorageException(error)
    }
}
