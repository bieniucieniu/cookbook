package com.bieniucieniu.cookbook.features.photos

import com.bieniucieniu.cookbook.core.http.ApiException
import io.micronaut.core.type.Argument
import io.micronaut.http.HttpMethod
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpResponse
import io.micronaut.http.HttpStatus
import io.micronaut.http.MutableHttpRequest
import io.micronaut.http.client.HttpClient
import io.micronaut.http.client.exceptions.HttpClientResponseException
import jakarta.inject.Singleton
import kotlinx.coroutines.reactive.awaitSingle
import java.net.URI
import java.time.Instant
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

/**
 * S3 over Micronaut's [HttpClient], signed with [SigV4]: path-style URLs (SeaweedFS), no checksums, no SDK.
 * Only the three object calls the API needs (plus [send] for tests).
 */
@Singleton
class S3PhotoStorage(private val client: HttpClient, private val config: S3Config) : PhotoStorage {
    private val endpoint = URI(config.endpoint.trimEnd('/'))
    private val origin = "${endpoint.scheme}://${endpoint.rawAuthority}"
    private val basePath = endpoint.rawPath.orEmpty().trimEnd('/')

    /** The Host header Micronaut sends: the port only when it is not the scheme's default. */
    private val host = when {
        endpoint.port == -1 -> endpoint.host
        endpoint.scheme == "http" && endpoint.port == 80 -> endpoint.host
        endpoint.scheme == "https" && endpoint.port == 443 -> endpoint.host
        else -> "${endpoint.host}:${endpoint.port}"
    }

    override suspend fun put(key: String, bytes: ByteArray, contentType: String) {
        storage { send(HttpMethod.PUT, objectPath(key), bytes, contentType) }
    }

    override suspend fun get(key: String): ByteArray? = storage {
        missingAsNull { send(HttpMethod.GET, objectPath(key)).body() ?: ByteArray(0) }
    }

    override suspend fun delete(key: String) {
        storage { missingAsNull { send(HttpMethod.DELETE, objectPath(key)) } }
    }

    /** `/{bucket}/{key}` with each key segment encoded. */
    private fun objectPath(key: String): String =
        "/${SigV4.encodeSegment(config.bucket)}/" + key.split('/').joinToString("/", transform = SigV4::encodeSegment)

    /** One signed request to [path] under the bucket root (e.g. `/cookbook` creates the bucket on PUT). */
    suspend fun send(
        method: HttpMethod,
        path: String,
        body: ByteArray = ByteArray(0),
        contentType: String? = null,
        now: Instant = Instant.now(),
    ): HttpResponse<ByteArray> {
        val fullPath = basePath + path
        val payloadHash = SigV4.sha256Hex(body)
        val amzDate = SigV4.amzDate(now)
        val signed = mapOf("host" to host, "x-amz-content-sha256" to payloadHash, "x-amz-date" to amzDate)
        val authorization = SigV4.authorization(
            method = method.name,
            path = fullPath,
            headers = signed,
            payloadHash = payloadHash,
            amzDate = amzDate,
            region = REGION,
            accessKey = config.accessKey,
            secretKey = config.secretKey,
        )
        val request: MutableHttpRequest<Any> = HttpRequest.create<Any>(method, origin + fullPath)
            .header("Host", host)
            .header("x-amz-content-sha256", payloadHash)
            .header("x-amz-date", amzDate)
            .header("Authorization", authorization)
        if (method == HttpMethod.PUT) request.body(body)
        if (contentType != null) request.header("Content-Type", contentType)
        return client.exchange(request, Argument.of(ByteArray::class.java)).awaitSingle()
    }

    private inline fun <T> missingAsNull(block: () -> T): T? = try {
        block()
    } catch (error: HttpClientResponseException) {
        if (error.status == HttpStatus.NOT_FOUND) null else throw error
    }

    private inline fun <T> storage(block: () -> T): T = try {
        block()
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        throw StorageException(error)
    }

    private companion object {
        /** SeaweedFS ignores the region, but it is part of the signature scope. */
        const val REGION = "us-east-1"
    }
}
