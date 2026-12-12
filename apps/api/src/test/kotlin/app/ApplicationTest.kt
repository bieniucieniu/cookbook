package com.bieniucieniu.cookbook.app

import com.bieniucieniu.cookbook.support.TestDatabase
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpResponse
import io.micronaut.http.HttpStatus
import io.micronaut.http.client.HttpClient
import io.micronaut.http.client.annotation.Client
import io.micronaut.http.client.exceptions.HttpClientResponseException
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import io.micronaut.test.support.TestPropertyProvider
import io.r2dbc.spi.ConnectionFactory
import jakarta.inject.Inject
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import kotlin.test.assertEquals

@MicronautTest(transactional = false)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ApplicationTest : TestPropertyProvider {
    override fun getProperties(): Map<String, String> = TestDatabase.properties()

    @Inject
    @field:Client("/")
    lateinit var client: HttpClient

    @Inject
    lateinit var connections: ConnectionFactory

    private fun exchange(request: HttpRequest<*>): HttpResponse<String> = try {
        client.toBlocking().exchange(request, String::class.java)
    } catch (error: HttpClientResponseException) {
        @Suppress("UNCHECKED_CAST")
        error.response as HttpResponse<String>
    }

    private fun get(path: String) = exchange(HttpRequest.GET<Any>(path))

    private fun HttpResponse<String>.text(): String = getBody(String::class.java).orElse("")

    @Test
    fun r2dbcConnectionsArePooled() {
        // r2dbc-pool is runtime-only, so compare by name.
        assertEquals("io.r2dbc.pool.ConnectionPool", connections::class.qualifiedName)
    }

    @Test
    fun root() {
        val response = get("/api/v1")
        assertEquals(HttpStatus.OK, response.status)
        assertEquals("Hello, Micronaut!", response.text())
    }

    @Test
    fun health() {
        val response = get("/api/v1/health")
        assertEquals(HttpStatus.OK, response.status)
        assertEquals("ok", response.text())
    }

    @Test
    fun swaggerJson() {
        val response = get("/api/v1/swagger/documentation.json")
        assertEquals(HttpStatus.OK, response.status)
        val body = response.text()
        for (expected in listOf(
            "\"openapi\"", "\"/api/v1/recipes\"", "\"/api/v1/recipes/{id}\"", "\"/api/v1/ingredients\"",
            "\"/api/v1/tools\"", "\"/api/v1/allergens\"", "listRecipes", "createRecipe", "listIngredients",
            "listTools", "listAllergens", "\"/api/v1/auth/login\"", "\"/api/v1/recipes/{id}/grants\"",
            "\"/api/v1/photos\"", "\"/api/v1/recipes/{id}/comments\"", "RecipeWrite", "GrantWrite", "NamedWrite",
            "AllergenSet", "IngredientAltSet", "ToolAltSet", "CommentWrite", "PhotoUpload",
        )) {
            assertEquals(true, body.contains(expected), "spec lists $expected")
        }
        assertEquals(false, body.contains("documentation.json"))
        assertEquals(false, body.contains("\"/api/v1/mcp\""))
        assertEquals(false, body.contains("oauth-protected-resource"))
    }

    @Test
    fun postRecipeWithoutSessionIsUnauthorized() {
        val response = exchange(HttpRequest.POST("/api/v1/recipes", """{"title":"x","nodes":[]}"""))
        assertEquals(HttpStatus.UNAUTHORIZED, response.status)
        assertEquals("""{"errors":["login required"]}""", response.text())
    }

    @Test
    fun anonymousWriteIsUnauthorizedBeforeTheBodyIsRead() {
        val response = exchange(HttpRequest.POST("/api/v1/recipes", "{}"))
        assertEquals(HttpStatus.UNAUTHORIZED, response.status)
        assertEquals("""{"errors":["login required"]}""", response.text())
        val badSession = exchange(HttpRequest.POST("/api/v1/recipes", "{}").header("Authorization", "Bearer nope"))
        assertEquals(HttpStatus.UNAUTHORIZED, badSession.status)
    }

    @Test
    fun nonIntegerIdIsBadRequest() {
        val response = get("/api/v1/allergens/abc")
        assertEquals(HttpStatus.BAD_REQUEST, response.status)
        assertEquals("""{"errors":["id must be an integer"]}""", response.text())
        val query = get("/api/v1/recipes?excludeIngredientId=x")
        assertEquals(HttpStatus.BAD_REQUEST, query.status)
        assertEquals("""{"errors":["excludeIngredientId must be an integer"]}""", query.text())
    }

    @Test
    fun unversionedPathsAreGone() {
        for (path in listOf("/health", "/recipes", "/swagger/documentation.json")) {
            assertEquals(HttpStatus.NOT_FOUND, get(path).status, path)
        }
        assertEquals(HttpStatus.OK, get("/api/v1/health").status)
    }

    @Test
    fun workosRoutesAnswer503WhenUnconfigured() {
        val response = get("/api/v1/auth/login")
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.status)
        assertEquals("""{"errors":["workos is not configured"]}""", response.text())
    }
}
