package com.bieniucieniu.cookbook.features.recipes

import com.bieniucieniu.cookbook.features.auth.AGENT_EMAIL
import com.bieniucieniu.cookbook.features.auth.AuthRepository
import com.bieniucieniu.cookbook.features.mcp.long
import com.bieniucieniu.cookbook.features.mcp.string
import com.bieniucieniu.cookbook.support.TestDatabase
import io.micronaut.http.HttpHeaders
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpResponse
import io.micronaut.http.HttpStatus
import io.micronaut.http.MutableHttpRequest
import io.micronaut.http.client.HttpClient
import io.micronaut.http.client.annotation.Client
import io.micronaut.http.client.exceptions.HttpClientResponseException
import io.micronaut.json.JsonMapper
import io.micronaut.json.tree.JsonNode
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import io.micronaut.test.support.TestPropertyProvider
import jakarta.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The API against a real Postgres (Testcontainers): wire format, transactions, and SQL error mapping. */
@MicronautTest(transactional = false)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RecipeApiTest : TestPropertyProvider {
    override fun getProperties(): Map<String, String> =
        TestDatabase.properties() + mapOf("cookbook.auth.agent-token" to AGENT_TOKEN)

    @Inject
    @field:Client("/")
    lateinit var client: HttpClient

    @Inject
    lateinit var users: AuthRepository

    @Inject
    lateinit var json: JsonMapper

    @BeforeAll
    fun agent() = runBlocking {
        users.upsertUser("agent_local", AGENT_EMAIL, "Agent", "Local")
        Unit
    }

    private fun send(request: MutableHttpRequest<*>, signedIn: Boolean = true): HttpResponse<String> {
        if (signedIn) request.header(HttpHeaders.AUTHORIZATION, "Bearer $AGENT_TOKEN")
        return try {
            client.toBlocking().exchange(request, String::class.java)
        } catch (error: HttpClientResponseException) {
            @Suppress("UNCHECKED_CAST")
            error.response as HttpResponse<String>
        }
    }

    private fun HttpResponse<String>.text(): String = getBody(String::class.java).orElse("")

    private fun HttpResponse<String>.tree(): JsonNode = json.readValue(text(), JsonNode::class.java)!!

    private fun createNamed(path: String, slug: String): Long {
        val response = send(HttpRequest.POST(path, """{"slug":"$slug","name":"$slug"}"""))
        assertEquals(HttpStatus.CREATED, response.status, response.text())
        return response.tree().long("id")!!
    }

    private fun recipeBody(
        title: String,
        ingredientId: Long,
        altId: Long,
        toolId: Long,
        keys: List<String> = listOf("a", "b"),
        madeWith: Long? = null,
        links: String = "[]",
        yield: String = "",
    ) = """
        {
          "title": "$title",
          $yield
          "links": $links,
          "nodes": [
            {"key": "${keys[0]}", "title": "Start", "spans": [{"ord": 0, "kind": "active", "seconds": 60}],
             "ingredients": [{"ingredientId": $ingredientId, "qty": 2.5, "unit": "g", "recipeId": $madeWith,
                              "alts": [{"altIngredientId": $altId, "ratio": 1.5}]}],
             "tools": [{"toolId": $toolId}]},
            {"key": "${keys[1]}", "title": "End", "ord": 1}
          ],
          "edges": [{"from": "${keys[0]}", "to": "${keys[1]}"}]
        }
    """.trimIndent()

    @Test
    fun catalogCrudAndDuplicateSlug() {
        val id = createNamed("/api/v1/allergens", "sesame")
        val duplicate = send(HttpRequest.POST("/api/v1/allergens", """{"slug":"sesame","name":"Again"}"""))
        assertEquals(HttpStatus.CONFLICT, duplicate.status)
        assertEquals("""{"errors":["conflict: duplicate value"]}""", duplicate.text())

        val invalid = send(HttpRequest.POST("/api/v1/allergens", """{"slug":"Bad Slug","name":" "}"""))
        assertEquals(HttpStatus.BAD_REQUEST, invalid.status)
        assertEquals(2, invalid.tree().get("errors")!!.size())

        val updated = send(HttpRequest.PUT("/api/v1/allergens/$id", """{"slug":"sesame-seed","name":"Sesame"}"""))
        assertEquals(HttpStatus.OK, updated.status)
        assertEquals("sesame-seed", updated.tree().string("slug"))

        assertEquals(HttpStatus.NO_CONTENT, send(HttpRequest.DELETE<Any>("/api/v1/allergens/$id")).status)
        val missing = send(HttpRequest.GET<Any>("/api/v1/allergens/$id"))
        assertEquals(HttpStatus.NOT_FOUND, missing.status)
        assertEquals("""{"errors":["allergen not found"]}""", missing.text())
    }

    @Test
    fun ingredientAllergensAndAltsRoundTrip() {
        val allergen = createNamed("/api/v1/allergens", "gluten")
        val flour = createNamed("/api/v1/ingredients", "flour")
        val rye = createNamed("/api/v1/ingredients", "rye-flour")
        val withAllergens = send(HttpRequest.PUT("/api/v1/ingredients/$flour/allergens", """{"allergenIds":[$allergen]}"""))
        assertEquals(HttpStatus.OK, withAllergens.status, withAllergens.text())
        val withAlts = send(HttpRequest.PUT("/api/v1/ingredients/$flour/alts", """{"alts":[{"altIngredientId":$rye,"ratio":0.75}]}"""))
        assertEquals(HttpStatus.OK, withAlts.status, withAlts.text())
        val body = withAlts.tree()
        assertEquals(allergen, body.get("allergenIds")!!.get(0)!!.numberValue.toLong())
        assertEquals(0.75, body.get("alts")!!.get(0)!!.get("ratio")!!.numberValue.toDouble())

        val unknown = send(HttpRequest.PUT("/api/v1/ingredients/$flour/allergens", """{"allergenIds":[999999]}"""))
        assertEquals(HttpStatus.CONFLICT, unknown.status)
        assertEquals("""{"errors":["unknown allergen id 999999"]}""", unknown.text())
    }

    @Test
    fun recipeRoundTripUsesDefaultsAndLowercaseEnums() {
        val egg = createNamed("/api/v1/ingredients", "egg")
        val duckEgg = createNamed("/api/v1/ingredients", "duck-egg")
        val pan = createNamed("/api/v1/tools", "pan")
        val created = send(HttpRequest.POST("/api/v1/recipes", recipeBody("Omelette", egg, duckEgg, pan)))
        assertEquals(HttpStatus.CREATED, created.status, created.text())
        val recipe = created.tree()
        assertEquals("public", recipe.string("visibility"))
        assertEquals(1L, recipe.long("cooks"))
        assertEquals(60L, recipe.long("handsOnMinSeconds"))
        val start = recipe.get("nodes")!!.get(0)!!
        assertEquals("none", start.string("branchMode"))
        assertEquals("active", start.get("spans")!!.get(0)!!.string("kind"))
        val use = start.get("ingredients")!!.get(0)!!
        assertEquals(2.5, use.get("qty")!!.numberValue.toDouble())
        assertEquals(1.5, use.get("alts")!!.get(0)!!.get("ratio")!!.numberValue.toDouble())
        assertEquals("active", start.get("tools")!!.get(0)!!.string("hold"))
        assertEquals("all_paths", recipe.get("ingredientFacts")!!.get(0)!!.string("presence"))

        val listed = send(HttpRequest.GET<Any>("/api/v1/recipes?excludeIngredientId=$egg"), signedIn = false)
        assertEquals(HttpStatus.OK, listed.status, listed.text())
        assertTrue(listed.text().contains("Omelette"))
    }

    @Test
    fun failedUpdateRollsBackTheWholeRecipe() {
        val egg = createNamed("/api/v1/ingredients", "egg-2")
        val duckEgg = createNamed("/api/v1/ingredients", "duck-egg-2")
        val pan = createNamed("/api/v1/tools", "pan-2")
        val id = send(HttpRequest.POST("/api/v1/recipes", recipeBody("Before", egg, duckEgg, pan))).tree().long("id")!!

        // attachPhotos runs after the graph is rewritten, inside the same transaction.
        val body = recipeBody("After", egg, duckEgg, pan, keys = listOf("x", "y"))
            .replace("\"edges\"", "\"photos\": [{\"id\": 999999}], \"edges\"")
        val failed = send(HttpRequest.PUT("/api/v1/recipes/$id", body))
        assertEquals(HttpStatus.BAD_REQUEST, failed.status)
        assertEquals("""{"errors":["photo not found"]}""", failed.text())

        val current = send(HttpRequest.GET<Any>("/api/v1/recipes/$id")).tree()
        assertEquals("Before", current.string("title"))
        assertEquals(listOf("a", "b"), current.get("nodes")!!.values().map { it.string("key") })
    }

    @Test
    fun commentsOnRemovedStepsAreDropped() {
        val egg = createNamed("/api/v1/ingredients", "egg-3")
        val duckEgg = createNamed("/api/v1/ingredients", "duck-egg-3")
        val pan = createNamed("/api/v1/tools", "pan-3")
        val id = send(HttpRequest.POST("/api/v1/recipes", recipeBody("Comments", egg, duckEgg, pan))).tree().long("id")!!
        val onA = send(HttpRequest.POST("/api/v1/recipes/$id/comments", """{"stepKey":"a","body":"hot pan"}"""))
        assertEquals(HttpStatus.CREATED, onA.status, onA.text())
        assertEquals(AGENT_EMAIL, onA.tree().string("email"))
        assertEquals(HttpStatus.CREATED, send(HttpRequest.POST("/api/v1/recipes/$id/comments", """{"stepKey":"b","body":"plate"}""")).status)

        val updated = send(HttpRequest.PUT("/api/v1/recipes/$id", recipeBody("Comments", egg, duckEgg, pan, keys = listOf("c", "b"))))
        assertEquals(HttpStatus.OK, updated.status, updated.text())
        val comments = updated.tree().get("comments")!!.values().map { it.string("stepKey") }
        assertEquals(listOf("b"), comments)
    }

    @Test
    fun usedIngredientCannotBeDeleted() {
        val egg = createNamed("/api/v1/ingredients", "egg-4")
        val duckEgg = createNamed("/api/v1/ingredients", "duck-egg-4")
        val pan = createNamed("/api/v1/tools", "pan-4")
        val created = send(HttpRequest.POST("/api/v1/recipes", recipeBody("Uses egg", egg, duckEgg, pan)))
        assertNotNull(created.tree().long("id"))
        val delete = send(HttpRequest.DELETE<Any>("/api/v1/ingredients/$egg"))
        assertEquals(HttpStatus.CONFLICT, delete.status)
        assertEquals("""{"errors":["conflict: foreign key"]}""", delete.text())
    }

    @Test
    fun privateRecipeIsHiddenFromAnonymous() {
        val egg = createNamed("/api/v1/ingredients", "egg-5")
        val duckEgg = createNamed("/api/v1/ingredients", "duck-egg-5")
        val pan = createNamed("/api/v1/tools", "pan-5")
        val body = recipeBody("Secret", egg, duckEgg, pan).replace("\"title\": \"Secret\",", "\"title\": \"Secret\", \"visibility\": \"private\",")
        val id = send(HttpRequest.POST("/api/v1/recipes", body)).tree().long("id")!!
        assertEquals(HttpStatus.NOT_FOUND, send(HttpRequest.GET<Any>("/api/v1/recipes/$id"), signedIn = false).status)
        assertEquals(HttpStatus.OK, send(HttpRequest.GET<Any>("/api/v1/recipes/$id")).status)
        assertEquals(HttpStatus.NO_CONTENT, send(HttpRequest.DELETE<Any>("/api/v1/recipes/$id")).status)
    }

    @Test
    fun writeWithoutLinksIsRejected() {
        val egg = createNamed("/api/v1/ingredients", "egg-6")
        val body = """{"title": "Old client", "nodes": [{"key": "a", "title": "A", "ingredients": [{"ingredientId": $egg}]}]}"""
        assertEquals(HttpStatus.BAD_REQUEST, send(HttpRequest.POST("/api/v1/recipes", body)).status)
    }

    @Test
    fun subRecipesAndLinksRoundTripWithRelatedSummaries() {
        val paste = createNamed("/api/v1/ingredients", "curry-paste-7")
        val chili = createNamed("/api/v1/ingredients", "chili-7")
        val flour = createNamed("/api/v1/ingredients", "flour-7")
        val pan = createNamed("/api/v1/tools", "pan-7")
        val pasteId = send(
            HttpRequest.POST("/api/v1/recipes", recipeBody("Paste", chili, flour, pan, yield = "\"yieldQty\": 200, \"yieldUnit\": \"g\","))
        ).tree().long("id")!!
        val naanId = send(HttpRequest.POST("/api/v1/recipes", recipeBody("Naan", flour, chili, pan))).tree().long("id")!!

        val created = send(
            HttpRequest.POST(
                "/api/v1/recipes",
                recipeBody("Curry", paste, chili, pan, madeWith = pasteId, links = """[{"recipeId": $naanId, "note": "bread"}]"""),
            ),
        )
        assertEquals(HttpStatus.CREATED, created.status, created.text())
        val curry = created.tree()
        val curryId = curry.long("id")!!
        assertEquals(pasteId, curry.get("nodes")!!.get(0)!!.get("ingredients")!!.get(0)!!.long("recipeId"))
        assertEquals(pasteId, curry.get("summary")!!.get("ingredients")!!.get(0)!!.long("recipeId"))
        assertEquals(naanId, curry.get("links")!!.get(0)!!.long("recipeId"))
        assertEquals("bread", curry.get("links")!!.get(0)!!.string("note"))
        val related = curry.get("related")!!.values().associateBy { it.long("id")!! }
        assertEquals(setOf(pasteId, naanId), related.keys)
        assertEquals(200.0, related.getValue(pasteId).get("yieldQty")!!.numberValue.toDouble())
        assertEquals("g", related.getValue(pasteId).string("yieldUnit"))
        assertEquals(chili, related.getValue(pasteId).get("summary")!!.get("ingredients")!!.get(0)!!.long("ingredientId"))

        // Paste made with curry would loop.
        val loop = send(HttpRequest.PUT("/api/v1/recipes/$pasteId", recipeBody("Paste", chili, flour, pan, madeWith = curryId)))
        assertEquals(HttpStatus.BAD_REQUEST, loop.status)
        assertEquals("""{"errors":["sub-recipes must not loop back to this recipe"]}""", loop.text())

        val self = send(HttpRequest.PUT("/api/v1/recipes/$naanId", recipeBody("Naan", flour, chili, pan, links = """[{"recipeId": $naanId}]""")))
        assertEquals(HttpStatus.BAD_REQUEST, self.status)

        val unknown = send(HttpRequest.POST("/api/v1/recipes", recipeBody("Ghost", paste, chili, pan, madeWith = 999999)))
        assertEquals("""{"errors":["unknown recipe 999999"]}""", unknown.text())
    }

    @Test
    fun privateSubRecipeIsLeftOutOfRelatedForOthers() {
        val paste = createNamed("/api/v1/ingredients", "secret-paste")
        val chili = createNamed("/api/v1/ingredients", "chili-8")
        val pan = createNamed("/api/v1/tools", "pan-8")
        val body = recipeBody("Secret paste", chili, paste, pan).replace("\"title\": \"Secret paste\",", "\"title\": \"Secret paste\", \"visibility\": \"private\",")
        val pasteId = send(HttpRequest.POST("/api/v1/recipes", body)).tree().long("id")!!
        val curryId = send(HttpRequest.POST("/api/v1/recipes", recipeBody("Open curry", paste, chili, pan, madeWith = pasteId))).tree().long("id")!!

        assertEquals(1, send(HttpRequest.GET<Any>("/api/v1/recipes/$curryId")).tree().get("related")!!.size())
        assertEquals(0, send(HttpRequest.GET<Any>("/api/v1/recipes/$curryId"), signedIn = false).tree().get("related")!!.size())
    }

    private companion object {
        const val AGENT_TOKEN = "test-agent-token"
    }
}
