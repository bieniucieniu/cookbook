package com.bieniucieniu.cookbook.workos

import io.micronaut.core.type.Argument
import io.micronaut.http.HttpHeaders
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpResponse
import io.micronaut.http.MediaType
import io.micronaut.http.MutableHttpRequest
import io.micronaut.http.client.HttpClient
import io.micronaut.http.client.exceptions.HttpClientResponseException
import io.micronaut.http.uri.UriBuilder
import io.micronaut.json.JsonMapper
import io.micronaut.json.tree.JsonNode
import kotlinx.coroutines.reactive.awaitSingle

/** JSON over Micronaut's [HttpClient]. Bodies stay text here; services decode them with [decode] / [page]. */
internal class WorkOsHttp(
    val baseUrl: String,
    private val client: HttpClient,
    val json: JsonMapper,
    private val apiKey: String?,
) {
    suspend fun post(
        path: String,
        body: Map<String, Any?>,
        emptyOk: Boolean = false,
        headers: Map<String, String> = emptyMap(),
    ): String {
        val request = HttpRequest.POST(url(path), encode(body)).contentType(MediaType.APPLICATION_JSON_TYPE)
        headers.forEach { (name, value) -> request.header(name, value) }
        return send(path, request, emptyOk)
    }

    suspend fun put(path: String, body: Map<String, Any?>, emptyOk: Boolean = false): String =
        send(path, HttpRequest.PUT(url(path), encode(body)).contentType(MediaType.APPLICATION_JSON_TYPE), emptyOk)

    suspend fun get(path: String, query: Map<String, String?> = emptyMap()): String {
        val target = UriBuilder.of(url(path))
        query.forEach { (name, value) -> if (value != null) target.queryParam(name, value) }
        return send(path, HttpRequest.GET<Any>(target.toString()), emptyOk = false)
    }

    suspend fun delete(path: String) {
        send(path, HttpRequest.DELETE<Any>(url(path)), emptyOk = true)
    }

    inline fun <reified T> decode(text: String): T =
        json.readValue(text, Argument.of(T::class.java)) ?: throw IllegalStateException("WorkOS response is null")

    inline fun <reified T> page(text: String): Page<T> =
        json.readValue(text, Argument.of(Page::class.java, T::class.java)) as Page<T>?
            ?: throw IllegalStateException("WorkOS response is null")

    fun tree(text: String): JsonNode = json.readValue(text, JsonNode::class.java) ?: JsonNode.nullNode()

    private fun encode(body: Map<String, Any?>): String = json.writeValueAsString(body)

    private fun url(path: String): String = baseUrl.trimEnd('/') + path

    private suspend fun send(path: String, request: MutableHttpRequest<*>, emptyOk: Boolean): String {
        request.header(HttpHeaders.USER_AGENT, USER_AGENT).accept(MediaType.APPLICATION_JSON_TYPE)
        if (apiKey != null) request.bearerAuth(apiKey)
        val response: HttpResponse<String> = try {
            client.exchange(request, Argument.STRING, Argument.STRING).awaitSingle()
        } catch (error: HttpClientResponseException) {
            throw error(path, error.response, error.response.getBody(String::class.java).orElse(""))
        } catch (error: WorkOSException) {
            throw error
        } catch (error: Exception) {
            throw TransportException(error.message ?: "WorkOS transport failure on $path", error)
        }
        val text = response.body().orEmpty()
        if (response.status.code !in 200..299) throw error(path, response, text)
        if (text.isBlank()) {
            if (emptyOk) return "{}"
            throw WorkOSGenericException("empty WorkOS response", response.status.code, null, requestId(response))
        }
        return text
    }

    private fun error(path: String, response: HttpResponse<*>, text: String): WorkOSException {
        val body = try {
            tree(text).takeIf { it.isObject }
        } catch (_: Exception) {
            null
        }
        fun field(name: String): String? = body?.get(name)?.takeIf { it.isString }?.stringValue
        val message = field("message") ?: field("error_description") ?: field("error") ?: "WorkOS request failed ($path)"
        val code = field("code") ?: field("error")
        val requestId = requestId(response)
        return when (val status = response.status.code) {
            400 -> BadRequestException(message, code, requestId)
            401 -> UnauthorizedException(message, code, requestId)
            404 -> NotFoundException(message, code, requestId)
            422 -> UnprocessableEntityException(message, code, requestId)
            429 -> RateLimitException(message, code, requestId, response.headers[HttpHeaders.RETRY_AFTER]?.toLongOrNull())
            in 500..599 -> GenericServerException(message, status, code, requestId)
            else -> WorkOSGenericException(message, status, code, requestId)
        }
    }

    private fun requestId(response: HttpResponse<*>): String? = response.headers["X-Request-ID"]

    private companion object {
        const val USER_AGENT = "cookbook-workos"
    }
}

/** A request body without its null fields (also inside nested maps and lists), as WorkOS expects. */
internal fun jsonBody(fields: Map<String, Any?>): Map<String, Any?> = buildMap {
    for ((name, value) in fields) clean(value, name)?.let { put(name, it) }
}

private fun clean(value: Any?, name: String): Any? = when (value) {
    null -> null
    is String, is Boolean, is Int, is Long -> value
    is Map<*, *> -> jsonBody(value.entries.associate { it.key.toString() to it.value })
    is List<*> -> value.mapNotNull { clean(it, name) }
    else -> error("unsupported json field $name")
}
