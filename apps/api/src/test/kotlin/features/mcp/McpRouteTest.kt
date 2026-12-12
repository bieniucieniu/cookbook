package com.bieniucieniu.cookbook.features.mcp

import com.bieniucieniu.cookbook.features.auth.Actor
import com.bieniucieniu.cookbook.features.auth.Authenticated
import com.bieniucieniu.cookbook.features.auth.OptionalWorkOS
import com.bieniucieniu.cookbook.features.auth.PkceAuthorizationUrl
import com.bieniucieniu.cookbook.features.auth.RemoteUser
import com.bieniucieniu.cookbook.features.auth.WorkOsAuth
import com.bieniucieniu.cookbook.features.catalog.domain.Allergen
import com.bieniucieniu.cookbook.features.catalog.domain.Ingredient
import com.bieniucieniu.cookbook.features.catalog.domain.Tool
import com.bieniucieniu.cookbook.features.recipes.domain.CommentResponse
import com.bieniucieniu.cookbook.features.recipes.domain.CommentWrite
import com.bieniucieniu.cookbook.features.recipes.domain.RecipeDetail
import com.bieniucieniu.cookbook.features.recipes.domain.RecipeWrite
import com.bieniucieniu.cookbook.support.TestDatabase
import com.bieniucieniu.cookbook.support.TestJwt
import io.micronaut.http.HttpHeaders
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpResponse
import io.micronaut.http.HttpStatus
import io.micronaut.http.MediaType
import io.micronaut.http.client.HttpClient
import io.micronaut.http.client.annotation.Client
import io.micronaut.http.client.exceptions.HttpClientResponseException
import io.micronaut.test.annotation.MockBean
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import io.micronaut.test.support.TestPropertyProvider
import jakarta.inject.Inject
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@MicronautTest(transactional = false)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class McpRouteTest : TestPropertyProvider {
    override fun getProperties(): Map<String, String> = TestDatabase.properties() + mapOf(
        "cookbook.auth.client-id" to "client_test",
        "cookbook.auth.api-key" to "sk_test",
        "cookbook.auth.authkit-domain" to "https://authkit.example",
        "cookbook.auth.mcp-resource-url" to "http://127.0.0.1:8080/api/v1/mcp",
    )

    @Inject
    @field:Client("/")
    lateinit var client: HttpClient

    @MockBean(McpHttp::class)
    fun http(): McpHttp = McpHttp { url ->
        when {
            url.endsWith("/oauth2/jwks") -> tokens.jwks
            url.endsWith("/.well-known/oauth-authorization-server") -> """{"issuer":"https://authkit.example"}"""
            else -> null
        }
    }

    @MockBean(OptionalWorkOS::class)
    fun workos(): OptionalWorkOS = OptionalWorkOS(FakeWorkOs)

    @MockBean(McpAccounts::class)
    fun accounts(): McpAccounts = RecordingAccounts

    @MockBean(McpCatalog::class)
    fun catalog(): McpCatalog = RecordingCatalog

    @MockBean(McpRecipes::class)
    fun recipes(): McpRecipes = ThrowingRecipes

    @BeforeEach
    fun reset() {
        RecordingAccounts.workosUserId = null
        RecordingAccounts.email = null
        RecordingCatalog.listed = false
    }

    private fun post(body: String, token: String? = null, origin: String? = null): HttpResponse<String> {
        val request = HttpRequest.POST("/api/v1/mcp", body).contentType(MediaType.APPLICATION_JSON_TYPE)
        if (token != null) request.header(HttpHeaders.AUTHORIZATION, "Bearer $token")
        if (origin != null) request.header(HttpHeaders.ORIGIN, origin)
        return try {
            client.toBlocking().exchange(request, String::class.java)
        } catch (error: HttpClientResponseException) {
            @Suppress("UNCHECKED_CAST")
            error.response as HttpResponse<String>
        }
    }

    private fun HttpResponse<String>.text(): String =
        getBody(String::class.java).orElse("")

    @Test
    fun missingTokenIsUnauthorized() {
        val response = post("""{"jsonrpc":"2.0","id":1,"method":"initialize"}""")
        assertEquals(HttpStatus.UNAUTHORIZED, response.status)
        val challenge = response.header(HttpHeaders.WWW_AUTHENTICATE).orEmpty()
        assertTrue(challenge.contains("resource_metadata="))
        assertTrue(challenge.contains("http://127.0.0.1:8080/.well-known/oauth-protected-resource"))
    }

    @Test
    fun protectedResourceDocument() {
        val body = client.toBlocking().retrieve("/.well-known/oauth-protected-resource")
        assertTrue(body.contains("http://127.0.0.1:8080/api/v1/mcp"))
        assertTrue(body.contains("https://authkit.example"))
        assertTrue(body.contains("header"))
    }

    @Test
    fun protectedResourceDocumentAtResourcePath() {
        val body = client.toBlocking().retrieve("/.well-known/oauth-protected-resource/api/v1/mcp")
        assertTrue(body.contains("http://127.0.0.1:8080/api/v1/mcp"))
        assertTrue(body.contains("https://authkit.example"))
    }

    @Test
    fun authorizationServerMetadataIsProxied() {
        val body = client.toBlocking().retrieve("/.well-known/oauth-authorization-server")
        assertEquals("""{"issuer":"https://authkit.example"}""", body)
    }

    @Test
    fun resourcePathParsing() {
        assertEquals("/api/v1/mcp", resourcePath("https://cookbook.example/api/v1/mcp/"))
        assertEquals(null, resourcePath("https://cookbook.example"))
        assertEquals(null, resourcePath("https://cookbook.example/"))
        assertEquals("http://127.0.0.1:8080", resourceOrigin("http://127.0.0.1:8080/api/v1/mcp"))
        assertEquals("https://cookbook.example", resourceOrigin("https://cookbook.example/api/v1/mcp"))
    }

    @Test
    fun activeTokenListsTools() {
        val initialized = post("""{"jsonrpc":"2.0","id":1,"method":"initialize"}""", tokens.good)
        assertEquals(HttpStatus.OK, initialized.status)
        assertTrue(initialized.text().contains("2025-03-26"))
        assertTrue(initialized.text().contains("cookbook"))

        val listed = post("""{"jsonrpc":"2.0","id":2,"method":"tools/list"}""", tokens.good)
        assertEquals(HttpStatus.OK, listed.status)
        assertTrue(listed.text().contains("create_recipe"))
    }

    @Test
    fun wrongAudienceIsUnauthorized() {
        val response = post("""{"jsonrpc":"2.0","id":1,"method":"ping"}""", tokens.badAudience)
        assertEquals(HttpStatus.UNAUTHORIZED, response.status)
        assertEquals(null, RecordingAccounts.workosUserId)
    }

    @Test
    fun expiredTokenIsUnauthorized() {
        val response = post("""{"jsonrpc":"2.0","id":1,"method":"ping"}""", tokens.expired)
        assertEquals(HttpStatus.UNAUTHORIZED, response.status)
        assertEquals(null, RecordingAccounts.workosUserId)
    }

    @Test
    fun listAllergensUsesUpsertedUser() {
        val response = post(
            """{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"list_allergens","arguments":{}}}""",
            tokens.fresh(),
        )
        assertEquals(HttpStatus.OK, response.status)
        assertTrue(response.text().contains("milk"))
        assertEquals("user_01", RecordingAccounts.workosUserId)
        assertEquals("ada@example.com", RecordingAccounts.email)
        assertEquals(true, RecordingCatalog.listed)
    }

    @Test
    fun notificationIsAccepted() {
        val response = post("""{"jsonrpc":"2.0","method":"notifications/initialized"}""", tokens.good)
        assertEquals(HttpStatus.ACCEPTED, response.status)
        assertEquals("", response.text())
    }

    @Test
    fun unknownMethodIsAnRpcError() {
        val response = post("""{"jsonrpc":"2.0","id":7,"method":"nope"}""", tokens.good)
        assertEquals(HttpStatus.OK, response.status)
        assertTrue(response.text().contains("-32601"))
    }

    @Test
    fun foreignOriginIsForbidden() {
        val response = post("""{"jsonrpc":"2.0","id":1,"method":"ping"}""", tokens.good, origin = "http://evil.example")
        assertEquals(HttpStatus.FORBIDDEN, response.status)
    }
}

/** AuthKit stand-in: one RSA key, its JWKS, and tokens signed with it. */
private class Tokens(val jwks: String, val good: String, val badAudience: String, val expired: String, val sign: (Long) -> String) {
    /** A token not yet in the gate's cache, so the WorkOS lookup and account upsert run. */
    fun fresh(): String = sign(4_000_000_000 + System.nanoTime() % 1_000_000)
}

private val tokens: Tokens by lazy {
    val pair = TestJwt.keyPair()
    fun sign(aud: String, exp: Long): String = TestJwt.sign(
        pair.private,
        buildJsonObject {
            put("iss", "https://authkit.example"); put("aud", aud); put("sub", "user_01"); put("exp", exp)
        },
        kid = "test",
    )
    Tokens(
        jwks = TestJwt.text(TestJwt.jwks(pair, "test")),
        good = sign("http://127.0.0.1:8080/api/v1/mcp", 4_000_000_000),
        badAudience = sign("https://other.example/mcp", 4_000_000_000),
        expired = sign("http://127.0.0.1:8080/api/v1/mcp", 1_000),
        sign = { exp -> sign("http://127.0.0.1:8080/api/v1/mcp", exp) },
    )
}

private object FakeWorkOs : WorkOsAuth {
    override fun authorizationUrlWithPkce(redirectUri: String, state: String) = PkceAuthorizationUrl("https://authkit.example", "v")
    override suspend fun authenticateWithCode(code: String, codeVerifier: String, ipAddress: String?, userAgent: String?): Authenticated =
        error("unused")
    override fun logoutUrl(sessionId: String, returnTo: String): String = error("unused")
    override suspend fun revokeSession(sessionId: String) = error("unused")
    override suspend fun user(id: String): RemoteUser =
        if (id == "user_01") RemoteUser("user_01", "ada@example.com", "Ada", "Lovelace") else error("unknown user $id")
}

private object RecordingAccounts : McpAccounts {
    @Volatile var workosUserId: String? = null
    @Volatile var email: String? = null

    override suspend fun account(workosUserId: String, email: String, firstName: String, lastName: String): Actor {
        this.workosUserId = workosUserId
        this.email = email
        return Actor(9)
    }
}

private object RecordingCatalog : McpCatalog {
    @Volatile var listed: Boolean = false

    override suspend fun listAllergens(): List<Allergen> {
        listed = true
        return listOf(Allergen(id = 3, slug = "milk", name = "Milk"))
    }

    override suspend fun listIngredients(): List<Ingredient> = error("unused")
    override suspend fun listTools(): List<Tool> = error("unused")
    override suspend fun createAllergen(slug: String, name: String): Allergen = error("unused")
    override suspend fun createIngredient(slug: String, name: String): Ingredient = error("unused")
    override suspend fun createTool(slug: String, name: String): Tool = error("unused")
}

private object ThrowingRecipes : McpRecipes {
    override suspend fun get(actor: Actor, id: Long): RecipeDetail = error("unused")
    override suspend fun create(actor: Actor, write: RecipeWrite): RecipeDetail = error("unused")
    override suspend fun update(actor: Actor, id: Long, write: RecipeWrite): RecipeDetail = error("unused")
    override suspend fun comment(actor: Actor, id: Long, write: CommentWrite): CommentResponse = error("unused")
}
