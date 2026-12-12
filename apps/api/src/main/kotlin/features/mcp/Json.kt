package com.bieniucieniu.cookbook.features.mcp

import io.micronaut.json.tree.JsonNode

/** Small builders over Micronaut's [JsonNode] for the hand-written MCP envelope and tool schemas. */
class JsonObjectBuilder {
    private val fields = LinkedHashMap<String, JsonNode>()

    fun put(name: String, value: JsonNode) {
        fields[name] = value
    }

    fun put(name: String, value: String) = put(name, JsonNode.createStringNode(value))

    fun put(name: String, value: Int) = put(name, JsonNode.createNumberNode(value))

    fun put(name: String, value: Long) = put(name, JsonNode.createNumberNode(value))

    fun put(name: String, value: Boolean) = put(name, JsonNode.createBooleanNode(value))

    fun build(): JsonNode = JsonNode.createObjectNode(fields)
}

class JsonArrayBuilder {
    private val items = mutableListOf<JsonNode>()

    fun add(value: JsonNode) {
        items += value
    }

    fun add(value: String) = add(JsonNode.createStringNode(value))

    fun build(): JsonNode = JsonNode.createArrayNode(items)
}

fun buildJsonObject(block: JsonObjectBuilder.() -> Unit): JsonNode = JsonObjectBuilder().apply(block).build()

fun buildJsonArray(block: JsonArrayBuilder.() -> Unit): JsonNode = JsonArrayBuilder().apply(block).build()

fun jsonObjectOf(fields: Map<String, JsonNode>): JsonNode = JsonNode.createObjectNode(LinkedHashMap(fields))

fun emptyJsonObject(): JsonNode = JsonNode.createObjectNode(emptyMap())

fun jsonString(value: String): JsonNode = JsonNode.createStringNode(value)

/** A string field, or null when missing or not a string. */
fun JsonNode.string(name: String): String? = get(name)?.takeIf { it.isString }?.stringValue

/** A whole-number field, or null when missing or not an integer. */
fun JsonNode.long(name: String): Long? {
    val node = get(name) ?: return null
    if (!node.isNumber) return null
    val number = node.numberValue
    val asLong = number.toLong()
    return asLong.takeIf { number.toDouble() == it.toDouble() }
}

/** Drops `null` fields everywhere, like kotlinx `explicitNulls = false`. */
fun JsonNode.withoutNulls(): JsonNode = when {
    isObject -> JsonNode.createObjectNode(
        LinkedHashMap<String, JsonNode>().also { out ->
            for ((name, value) in entries()) if (!value.isNull) out[name] = value.withoutNulls()
        },
    )
    isArray -> JsonNode.createArrayNode(values().map { it.withoutNulls() })
    else -> this
}

/** Four-space indented JSON, as kotlinx `prettyPrint` wrote the MCP tool results. */
fun JsonNode.pretty(): String = StringBuilder().also { appendPretty(this, it, 0) }.toString()

private fun appendPretty(node: JsonNode, out: StringBuilder, depth: Int) {
    val indent = "    "
    when {
        node.isObject -> {
            val entries = node.entries().toList()
            if (entries.isEmpty()) {
                out.append("{}")
                return
            }
            out.append("{\n")
            entries.forEachIndexed { index, (name, value) ->
                out.append(indent.repeat(depth + 1)).append(quote(name)).append(": ")
                appendPretty(value, out, depth + 1)
                if (index < entries.lastIndex) out.append(',')
                out.append('\n')
            }
            out.append(indent.repeat(depth)).append('}')
        }
        node.isArray -> {
            val values = node.values().toList()
            if (values.isEmpty()) {
                out.append("[]")
                return
            }
            out.append("[\n")
            values.forEachIndexed { index, value ->
                out.append(indent.repeat(depth + 1))
                appendPretty(value, out, depth + 1)
                if (index < values.lastIndex) out.append(',')
                out.append('\n')
            }
            out.append(indent.repeat(depth)).append(']')
        }
        node.isString -> out.append(quote(node.stringValue))
        node.isNull -> out.append("null")
        node.isBoolean -> out.append(node.booleanValue)
        else -> out.append(node.numberValue.toString())
    }
}

private fun quote(text: String): String = buildString {
    append('"')
    for (char in text) {
        when {
            char == '"' -> append("\\\"")
            char == '\\' -> append("\\\\")
            char == '\n' -> append("\\n")
            char == '\r' -> append("\\r")
            char == '\t' -> append("\\t")
            char < ' ' -> append("\\u%04x".format(char.code))
            else -> append(char)
        }
    }
    append('"')
}
