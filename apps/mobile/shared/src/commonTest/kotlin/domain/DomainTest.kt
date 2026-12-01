package com.bieniucieniu.cookbook.mobile.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class UnitsTest {
    @Test
    fun formatsQuantitiesLikeTheWeb() {
        assertEquals("2", formatQty(2.0))
        assertEquals("1.5", formatQty(1.5))
        assertEquals("0.33", formatQty(1.0 / 3))
        assertEquals("200 g", formatAmount(200.0, "g"))
        assertEquals("pinch", formatAmount(null, "pinch"))
    }

    @Test
    fun formatsDurations() {
        assertEquals("5 min", formatDuration(300))
        assertEquals("1 h", formatDuration(3600))
        assertEquals("1 h 30 min", formatDuration(5400))
        assertEquals("5 min", formatSpan(300, 300))
        assertEquals("5 min–10 min", formatSpan(300, 600))
        assertEquals("01:05", formatClock(65))
        assertEquals("1:00:00", formatClock(3600))
    }

    @Test
    fun scalesIngredientsByCooks() {
        assertEquals(300.0, scaleQty(100.0, 2, 6))
        assertEquals(null, scaleAmount(null, 2, 4))
    }
}

class CatalogTest {
    /** Expected values come from the web's `slugify` (apps/web/src/lib/catalog.ts) run in Node. */
    @Test
    fun slugsMatchTheWeb() {
        assertEquals("creme-brulee", slugify("Crème brûlée"))
        assertEquals("tomato-eggs", slugify("Tomato  eggs!"))
        assertEquals("item-g88x7l", slugify("Борщ"))
        assertEquals("jalapeno", slugify("Jalapeño"))
        assertEquals("zurek", slugify("Żurek"))
        assertEquals("osos-z1as3l", slugify("Łosoś"))
    }
}

class RecipeGraphTest {
    private fun node(key: String, ord: Int, mode: BranchMode = BranchMode.None) = DraftNode(key = key, ord = ord, branchMode = mode)

    private fun edges(vararg pairs: Pair<String, String>) = pairs.map { Edge(it.first, it.second) }

    @Test
    fun lanesGroupByDepth() {
        val nodes = listOf(node("a", 0), node("b", 1), node("c", 2), node("d", 3))
        val graph = edges("a" to "b", "a" to "c", "b" to "d", "c" to "d")
        assertEquals(listOf(listOf("a"), listOf("b", "c"), listOf("d")), lanes(nodes, graph).map { row -> row.map { it.key } })
        assertEquals(mapOf("a" to 1, "b" to 2, "c" to 3, "d" to 4), stepNumbers(nodes, graph))
    }

    @Test
    fun rowModeFollowsTheParentSplit() {
        val nodes = listOf(node("a", 0, BranchMode.Xor), node("b", 1), node("c", 2), node("d", 3))
        val graph = edges("a" to "b", "a" to "c", "b" to "d", "c" to "d")
        val row = lanes(nodes, graph)[1]
        assertEquals(RowMode.Xor, rowMode(row, nodes, graph))
        assertEquals(setOf("b", "c"), xorArmSteps(nodes, graph))
        val modes = deriveModes(nodes, graph)
        assertEquals(BranchMode.Xor, modes.getValue("a").branchMode)
        assertEquals(BranchMode.Xor, modes.getValue("d").joinMode)
    }

    @Test
    fun validatesOpenSplitsAndCycles() {
        val open = listOf(node("a", 0), node("b", 1), node("c", 2))
        assertEquals(listOf(GraphIssue("a", IssueKind.OpenSplit)), validateGraph(open, edges("a" to "b", "a" to "c")))
        val loop = listOf(node("a", 0), node("b", 1))
        assertEquals(IssueKind.Cycle, validateGraph(loop, edges("a" to "b", "b" to "a")).first().issue)
    }

    @Test
    fun placementNeedsAStepBefore() {
        val nodes = listOf(node("a", 0))
        assertIs<PlacementCheck.No>(placement("a", Relation.Alt, nodes, emptyList()))
        assertEquals(PlacementCheck.Ok, placement("a", Relation.Next, nodes, emptyList()))
    }

    @Test
    fun detachClosesAChain() {
        assertEquals(edges("a" to "c"), detachEdges("b", edges("a" to "b", "b" to "c")))
    }
}

class DraftActionsTest {
    @Test
    fun buildsALinearRecipeAndAnAlternative() {
        var draft = blankDraft()
        val first = draft.addStep(Relation.Next).also { draft = it.draft }.key!!
        val second = draft.addStep(Relation.Next, first).also { draft = it.draft }.key!!
        val third = draft.addStep(Relation.Next, second).also { draft = it.draft }.key!!
        assertEquals(listOf(Edge(first, second), Edge(second, third)), draft.edges.map { Edge(it.from, it.to) })

        val alt = draft.addStep(Relation.Alt, second).also { draft = it.draft }.key!!
        assertTrue(draft.edges.any { it.from == first && it.to == alt })
        assertTrue(draft.edges.any { it.from == alt && it.to == third })
        assertEquals(BranchMode.Xor, draft.nodes.first { it.key == first }.branchMode)
        assertEquals(emptyList(), validateGraph(draft.nodes, draft.edges))

        draft = draft.removeStep(alt)
        assertEquals(listOf(Edge(first, second), Edge(second, third)), draft.edges.map { Edge(it.from, it.to) })
    }

    @Test
    fun optionalFollowsOtherUses() {
        var draft = blankDraft()
        val a = draft.addStep(Relation.Next).also { draft = it.draft }.key!!
        val b = draft.addStep(Relation.Next, a).also { draft = it.draft }.key!!
        draft = draft.addIngredient(a, 1).setIngredientOptional(1, true).addIngredient(b, 1)
        assertTrue(draft.nodes.all { node -> node.ingredients.all { it.optional } })
        val summary = summarize(draft.nodes, draft.edges)
        assertEquals(false, summary.ingredients.single().conflict)
    }

    @Test
    fun warningsBlockAnEmptyDraft() {
        val warnings = draftWarnings(blankDraft(), emptyList(), RecipeSummary(emptyList(), emptyList()), Catalog())
        assertEquals(listOf("Add a name", "Add a first step"), warnings.map { it.text })
    }

    @Test
    fun summarySumsAmountsPerUnit() {
        var draft = blankDraft()
        val a = draft.addStep(Relation.Next).also { draft = it.draft }.key!!
        val b = draft.addStep(Relation.Next, a).also { draft = it.draft }.key!!
        draft = draft.addIngredient(a, 1).patchIngredient(a, 1) { it.copy(qty = 100.0, unit = "g") }
            .addIngredient(b, 1).patchIngredient(b, 1) { it.copy(qty = 50.0, unit = "g") }
        assertEquals(listOf(SummaryAmount(150.0, "g")), summarize(draft.nodes, draft.edges).ingredients.single().amounts)
        assertEquals(stepSeconds(draft.nodes[0]), 0)
    }
}
