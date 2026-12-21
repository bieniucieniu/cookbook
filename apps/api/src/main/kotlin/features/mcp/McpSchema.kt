package com.bieniucieniu.cookbook.features.mcp

import io.micronaut.json.tree.JsonNode

internal const val RECIPE_HELP =
    "nodes[].body is the step method. Step notes are comments, not a node field. Do not send photos; images stay a browser upload. One start step and one end step. branchMode and joinMode are none when that side has at most one edge, otherwise and or xor."

private fun enumSchema(vararg values: String, description: String? = null): JsonNode = buildJsonObject {
    put("type", "string")
    put("enum", buildJsonArray { values.forEach { add(jsonString(it)) } })
    if (description != null) put("description", description)
}

private fun stringSchema(description: String? = null): JsonNode = buildJsonObject {
    put("type", "string")
    if (description != null) put("description", description)
}

private fun intSchema(description: String? = null, minimum: Int? = null): JsonNode = buildJsonObject {
    put("type", "integer")
    if (minimum != null) put("minimum", minimum)
    if (description != null) put("description", description)
}

private fun numberSchema(description: String? = null, minimum: Int? = null): JsonNode = buildJsonObject {
    put("type", "number")
    if (minimum != null) put("minimum", minimum)
    if (description != null) put("description", description)
}

private fun obj(properties: JsonNode, required: List<String> = emptyList()): JsonNode = buildJsonObject {
    put("type", "object")
    put("properties", properties)
    if (required.isNotEmpty()) {
        put("required", buildJsonArray { required.forEach { add(jsonString(it)) } })
    }
}

private fun props(vararg pairs: Pair<String, JsonNode>): JsonNode = jsonObjectOf(mapOf(*pairs))

internal fun emptyInputSchema(): JsonNode = obj(emptyJsonObject())

internal fun namedInputSchema(): JsonNode = obj(
    props(
        "slug" to stringSchema("Lowercase words joined by hyphens"),
        "name" to stringSchema(),
    ),
    required = listOf("slug", "name"),
)

internal fun recipeIdInputSchema(): JsonNode = obj(
    props("recipeId" to intSchema("Recipe id", minimum = 1)),
    required = listOf("recipeId"),
)

internal fun commentInputSchema(): JsonNode = obj(
    props(
        "recipeId" to intSchema("Recipe id", minimum = 1),
        "stepKey" to stringSchema("Node key on the recipe"),
        "body" to stringSchema(),
    ),
    required = listOf("recipeId", "stepKey", "body"),
)

private fun spanSchema(): JsonNode = obj(
    props(
        "ord" to intSchema(minimum = 0),
        "kind" to enumSchema("active", "wait"),
        "seconds" to intSchema(minimum = 0),
    ),
    required = listOf("ord", "kind", "seconds"),
)

private fun nodeSchema(): JsonNode = obj(
    props(
        "key" to stringSchema("Stable step key. Comments use this key"),
        "title" to stringSchema(),
        "body" to stringSchema("Step method. Not notes"),
        "branchMode" to enumSchema(
            "none",
            "and",
            "xor",
            description = "none with 0 or 1 outgoing edge; and or xor when there are more",
        ),
        "joinMode" to enumSchema(
            "none",
            "and",
            "xor",
            description = "none with 0 or 1 incoming edge; and or xor when there are more",
        ),
        "repeatMin" to intSchema(minimum = 1),
        "repeatMax" to intSchema(minimum = 1),
        "ord" to intSchema(minimum = 0),
        "spans" to buildJsonObject {
            put("type", "array")
            put("items", spanSchema())
        },
        "ingredients" to buildJsonObject {
            put("type", "array")
            put("items", obj(
                props(
                    "ingredientId" to intSchema("Catalog ingredient id", minimum = 1),
                    "qty" to numberSchema(minimum = 0),
                    "unit" to stringSchema(),
                    "optional" to buildJsonObject {
                        put("type", "boolean")
                        put("description", "Same value in every step that uses this ingredient")
                    },
                    "alts" to buildJsonObject {
                        put("type", "array")
                        put("description", "Swaps this step accepts")
                        put("items", ingredientSwapSchema())
                    },
                    "recipeId" to intSchema(
                        "Recipe that makes this ingredient (e.g. curry paste). The cook picks make or buy. One recipe per ingredient across steps",
                        minimum = 1,
                    ),
                ),
                required = listOf("ingredientId"),
            ))
        },
        "tools" to buildJsonObject {
            put("type", "array")
            put("items", obj(
                props(
                    "toolId" to intSchema("Catalog tool id", minimum = 1),
                    "optional" to buildJsonObject {
                        put("type", "boolean")
                        put("description", "Same value in every step that uses this tool")
                    },
                    "hold" to enumSchema("active", "span", description = "active during the step, or span for the timed span"),
                    "alts" to buildJsonObject {
                        put("type", "array")
                        put("description", "Swaps this step accepts")
                        put("items", toolSwapSchema())
                    },
                ),
                required = listOf("toolId"),
            ))
        },
    ),
    required = listOf("key", "title"),
)

private fun edgeSchema(): JsonNode = obj(
    props(
        "from" to stringSchema(),
        "to" to stringSchema(),
        "label" to stringSchema(),
    ),
    required = listOf("from", "to"),
)

private fun ingredientSwapSchema(): JsonNode = obj(
    props(
        "altIngredientId" to intSchema(minimum = 1),
        "ratio" to numberSchema("Swap quantity / original quantity", minimum = 0),
        "note" to stringSchema(),
    ),
    required = listOf("altIngredientId"),
)

private fun toolSwapSchema(): JsonNode = obj(
    props(
        "altToolId" to intSchema(minimum = 1),
        "note" to stringSchema(),
    ),
    required = listOf("altToolId"),
)

internal fun recipeInputSchema(includeRecipeId: Boolean): JsonNode {
    val fields = mutableListOf<Pair<String, JsonNode>>()
    val required = mutableListOf("title", "nodes", "links")
    if (includeRecipeId) {
        fields += "recipeId" to intSchema("Recipe id", minimum = 1)
        required += "recipeId"
    }
    fields += listOf(
        "title" to stringSchema(),
        "description" to stringSchema("Method intro"),
        "notes" to stringSchema("Cook's notes for the whole recipe. Not a thread"),
        "cooks" to intSchema(minimum = 1),
        "visibility" to enumSchema("public", "private"),
        "nodes" to buildJsonObject {
            put("type", "array")
            put("minItems", 1)
            put("items", nodeSchema())
        },
        "edges" to buildJsonObject {
            put("type", "array")
            put("items", edgeSchema())
        },
        "yieldQty" to numberSchema("How much one batch makes, so a recipe using it as an ingredient can scale it", minimum = 0),
        "yieldUnit" to stringSchema("Unit of yieldQty"),
        "links" to buildJsonObject {
            put("type", "array")
            put("description", "Recipes that go well with this one (a side, bread). Send [] for none; update replaces them")
            put("items", obj(
                props(
                    "recipeId" to intSchema("Linked recipe id", minimum = 1),
                    "note" to stringSchema(),
                ),
                required = listOf("recipeId"),
            ))
        },
    )
    return obj(jsonObjectOf(fields.toMap()), required)
}

internal fun toolDefinition(
    name: String,
    description: String,
    schema: JsonNode,
    readOnly: Boolean = false,
    destructive: Boolean = false,
    idempotent: Boolean = false,
): JsonNode = buildJsonObject {
    put("name", name)
    put("description", description)
    put("inputSchema", schema)
    put("annotations", buildJsonObject {
        if (readOnly) put("readOnlyHint", true)
        if (destructive) put("destructiveHint", true)
        if (idempotent) put("idempotentHint", true)
        put("openWorldHint", true)
    })
}
