package com.bieniucieniu.cookbook.features.mcp

import com.bieniucieniu.cookbook.app.ApiVersion
import com.bieniucieniu.cookbook.core.http.ApiException
import com.bieniucieniu.cookbook.core.http.ErrorBody
import com.bieniucieniu.cookbook.core.http.workosNotConfigured
import com.bieniucieniu.cookbook.features.auth.Actor
import com.bieniucieniu.cookbook.features.auth.AuthConfig
import io.micronaut.http.HttpHeaders
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpResponse
import io.micronaut.http.HttpStatus
import io.micronaut.http.MediaType
import io.micronaut.http.annotation.Body
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.PathVariable
import io.micronaut.http.annotation.Post
import io.micronaut.json.JsonMapper
import io.micronaut.json.tree.JsonNode
import io.micronaut.security.annotation.Secured
import io.micronaut.security.rules.SecurityRule
import io.swagger.v3.oas.annotations.Hidden

/** OAuth discovery for the MCP endpoint. RFC 8414 / RFC 9728 put these at the host root, outside the API version. */
@Controller("/.well-known")
@Secured(SecurityRule.IS_ANONYMOUS)
@Hidden
class McpWellKnownController(private val auth: McpAuth, private val config: AuthConfig) {
    @Get("/oauth-protected-resource")
    fun protectedResource(request: HttpRequest<*>): JsonNode {
        preflight(request, config)
        return auth.protectedResource()
    }

    // RFC 9728 §3.1: clients without a WWW-Authenticate hint insert the resource path after the
    // well-known segment (`/.well-known/oauth-protected-resource/api/v1/mcp`) and fall back to the root.
    @Get("/oauth-protected-resource/{+path}")
    fun protectedResourceAtPath(@PathVariable path: String, request: HttpRequest<*>): JsonNode {
        if ("/${path.trim('/')}" != resourcePath(config.mcpResourceUrl)) {
            throw ApiException(HttpStatus.NOT_FOUND, listOf("not found"))
        }
        preflight(request, config)
        return auth.protectedResource()
    }

    @Get("/oauth-authorization-server")
    suspend fun authorizationServer(request: HttpRequest<*>): HttpResponse<String> {
        preflight(request, config)
        val metadata = auth.authorizationServerMetadata()
            ?: throw ApiException(HttpStatus.BAD_GATEWAY, listOf("authorization server metadata unavailable"))
        return HttpResponse.ok(metadata).contentType(MediaType.APPLICATION_JSON_TYPE)
    }
}

/** Remote MCP: one JSON-RPC message per POST, JSON answer, WorkOS AuthKit OAuth bearer. */
@Controller("${ApiVersion.V1}/mcp")
@Secured(SecurityRule.IS_ANONYMOUS)
@Hidden
class McpController(
    private val auth: McpAuth,
    private val tools: McpTools,
    private val config: AuthConfig,
    private val json: JsonMapper,
) {
    @Post(consumes = [MediaType.APPLICATION_JSON, MediaType.TEXT_PLAIN, MediaType.ALL])
    suspend fun post(request: HttpRequest<*>, @Body body: String?): HttpResponse<*> {
        preflight(request, config)
        return when (val gate = auth.gate(request.headers[HttpHeaders.AUTHORIZATION])) {
            McpGate.Unconfigured -> throw workosNotConfigured()
            McpGate.Denied -> HttpResponse.status<ErrorBody>(HttpStatus.UNAUTHORIZED)
                .header(HttpHeaders.WWW_AUTHENTICATE, auth.challenge())
                .body(ErrorBody(listOf("Authorization needed")))
            is McpGate.Ready -> dispatch(body, gate.actor)
        }
    }

    private suspend fun dispatch(text: String?, actor: Actor): HttpResponse<*> {
        val message = try {
            text?.let { json.readValue(it, JsonNode::class.java) }?.takeIf { it.isObject }
        } catch (_: Exception) {
            null
        } ?: return HttpResponse.badRequest(rpcError(null, -32700, "parse error"))
        val id = message.get("id")
        val method = message.string("method")
            ?: return HttpResponse.badRequest(rpcError(null, -32600, "invalid request"))
        if (id == null || id.isNull) return HttpResponse.accepted<Any>()
        val params = message.get("params")?.takeIf { it.isObject } ?: emptyJsonObject()
        val result = when (method) {
            "initialize" -> initializeResult()
            "ping" -> emptyJsonObject()
            "tools/list" -> buildJsonObject { put("tools", tools.definitions) }
            "tools/call" -> {
                val name = params.string("name") ?: return HttpResponse.ok(rpcError(id, -32602, "tool name is required"))
                val arguments = params.get("arguments")?.takeIf { it.isObject } ?: emptyJsonObject()
                tools.call(name, arguments, actor)
            }
            else -> return HttpResponse.ok(rpcError(id, -32601, "method not found"))
        }
        return HttpResponse.ok(rpcResult(id, result))
    }
}

/** Shared by every MCP route: 503 until WorkOS is configured, 403 for a foreign browser Origin. */
private fun preflight(request: HttpRequest<*>, config: AuthConfig) {
    if (!config.mcpConfigured) throw workosNotConfigured()
    val origin = request.headers[HttpHeaders.ORIGIN]
    if (origin.isNullOrBlank() || origin.trimEnd('/') == resourceOrigin(config.mcpResourceUrl)) return
    throw ApiException(HttpStatus.FORBIDDEN, listOf("origin rejected"))
}

private fun initializeResult(): JsonNode = buildJsonObject {
    put("protocolVersion", "2025-03-26")
    put("capabilities", buildJsonObject {
        put("tools", buildJsonObject { put("listChanged", false) })
    })
    put("serverInfo", buildJsonObject {
        put("name", "cookbook")
        put("version", "0.0.0")
    })
}

private fun rpcResult(id: JsonNode, result: JsonNode): JsonNode = buildJsonObject {
    put("jsonrpc", "2.0")
    put("id", id)
    put("result", result)
}

private fun rpcError(id: JsonNode?, code: Int, message: String): JsonNode = buildJsonObject {
    put("jsonrpc", "2.0")
    if (id != null && !id.isNull) put("id", id)
    put("error", buildJsonObject {
        put("code", code)
        put("message", message)
    })
}
