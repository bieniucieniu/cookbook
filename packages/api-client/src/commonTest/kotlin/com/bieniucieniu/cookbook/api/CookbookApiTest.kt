package com.bieniucieniu.cookbook.api

import com.bieniucieniu.cookbook.api.client.models.RecipeListItem
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CookbookApiTest {
    @Test
    fun listRecipesCallsVersionedPathAndDecodes() = runTest {
        val engine = MockEngine { request ->
            assertEquals(HttpMethod.Get, request.method)
            assertEquals("http://api.test/api/v1/recipes", request.url.toString())
            respond(
                content = """
                    [{"id":1,"title":"Pancakes","cooks":2,"visibility":"public",
                      "handsOnMinSeconds":600,"handsOnMaxSeconds":900,
                      "elapsedMinSeconds":1200,"elapsedMaxSeconds":1500,
                      "missingCount":0,"dislikeHits":0,"extra":"ignored"}]
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val client = HttpClient(engine) { installCookbookDefaults() }

        val response = CookbookApi("http://api.test/", client).recipes.listRecipes()

        assertTrue(response.success)
        val recipes = response.body()
        assertEquals(1, recipes.size)
        assertEquals("Pancakes", recipes.single().title)
        assertEquals(RecipeListItem.Visibility.PUBLIC, recipes.single().visibility)
        client.close()
    }
}
