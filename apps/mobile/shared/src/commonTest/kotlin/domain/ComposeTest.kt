package com.bieniucieniu.cookbook.mobile.domain

import com.bieniucieniu.cookbook.api.client.models.Presence
import com.bieniucieniu.cookbook.api.client.models.RelatedRecipe
import com.bieniucieniu.cookbook.api.client.models.SummaryIngredient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import com.bieniucieniu.cookbook.api.client.models.RecipeSummary as ApiSummary
import com.bieniucieniu.cookbook.api.client.models.SummaryAmount as ApiAmount

/** The same cases as the web's `composeList` (apps/web/src/lib/recipe-compose.ts). */
class ComposeTest {
    private fun summary(vararg lines: Triple<Long, Double, String>) = ApiSummary(
        ingredients = lines.map { (id, qty, unit) ->
            SummaryIngredient(id, "i$id", listOf(ApiAmount(qty, unit)), false, Presence.AllPaths, emptyList(), emptyList())
        },
        tools = emptyList(),
        stepCount = 1,
    )

    private fun related(id: Long, title: String, cooks: Int, yieldQty: Double?, yieldUnit: String?, summary: ApiSummary) =
        RelatedRecipe(id, title, cooks, 0, 0, 0, 0, summary, yieldQty, yieldUnit)

    // Curry (1) uses 50 g paste (ingredient 1, made by recipe 2) and 1 pcs of ingredient 11.
    private val paste = related(2, "Paste", 1, 200.0, "g", summary(Triple(10, 40.0, "g"), Triple(11, 4.0, "pcs")))
    private val naan = related(3, "Naan", 2, null, null, summary(Triple(11, 2.0, "pcs"), Triple(12, 300.0, "g")))
    private val main = ComposeSummary(
        ingredients = listOf(
            ComposeLine(1, listOf(SummaryAmount(50.0, "g")), false, emptyList(), recipeId = 2),
            ComposeLine(11, listOf(SummaryAmount(1.0, "pcs")), false, emptyList()),
        ),
        tools = emptyList(),
    )

    private fun compose(make: Set<Long>, meal: List<Long>, scale: Double, cooks: Int) =
        composeList(1, main, listOf(paste, naan), make, meal, scale, cooks)

    private fun ComposedList.amount(id: Long) = ingredients.single { it.id == id }.amounts.single().qty

    @Test
    fun buyKeepsTheSubProduct() {
        val list = compose(emptySet(), emptyList(), 1.0, 1)
        assertEquals(listOf(1L, 11L), list.ingredients.map { it.id })
        assertEquals(50.0, list.amount(1))
        assertEquals(listOf(SubProduct(1, paste, made = false, guess = false)), list.subProducts)
    }

    @Test
    fun makeScalesTheSubRecipeToTheAmountUsed() {
        val list = compose(setOf(1L), emptyList(), 2.0, 2)
        // 50 g × 2 cooks = 100 g of a 200 g batch: half the paste recipe.
        assertEquals(20.0, list.amount(10))
        assertEquals(4.0, list.amount(11))
        assertEquals(listOf(2L, 1L), list.ingredients.single { it.id == 11L }.from)
        assertTrue(list.subProducts.single().made)
    }

    @Test
    fun mealAddsLinkedRecipesScaledToCooks() {
        val list = compose(setOf(1L), listOf(3L), 1.0, 1)
        assertEquals(10.0, list.amount(10))
        assertEquals(3.0, list.amount(11))
        assertEquals(150.0, list.amount(12))
    }

    @Test
    fun yieldInAnotherUnitCountsOneBatch() {
        assertEquals(Batches(1.0, guess = true), batches(listOf(SummaryAmount(2.0, "tbsp")), 1.0, 200.0, "g"))
        assertEquals(Batches(0.25, guess = false), batches(listOf(SummaryAmount(50.0, "G ")), 1.0, 200.0, "g"))
    }

    @Test
    fun newUseTakesOverTheRecipeThatMakesIt() {
        val draft = blankDraft().copy(nodes = listOf(blankNode(0, "a"), blankNode(1, "b")))
            .addIngredient("a", 1).setIngredientRecipe(1, 2).addIngredient("b", 1)
        assertEquals(listOf(2L, 2L), draft.nodes.map { it.ingredients.single().recipeId })
        assertEquals(2L, summarize(draft.nodes, draft.edges).ingredients.single().recipeId)
        val write = draftToWrite(draft.addLink(3).addLink(3).setLinkNote(3, " bread ").copy(yieldQty = 200.0, yieldUnit = "g"))
        assertEquals(listOf(3L to "bread"), write.links.orEmpty().map { it.recipeId to it.note })
        assertEquals(2L, write.nodes.first().ingredients.single().recipeId)
        assertEquals(200.0 to "g", write.yieldQty to write.yieldUnit)
    }
}
