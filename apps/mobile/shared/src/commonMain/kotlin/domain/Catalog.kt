package com.bieniucieniu.cookbook.mobile.domain

/** Port of the pure parts of `apps/web/src/lib/catalog.ts`. */
data class CatalogItem(val id: Long, val slug: String, val name: String)

/** The ingredient and tool dictionaries, for turning ids into names. */
data class Catalog(val ingredients: List<CatalogItem> = emptyList(), val tools: List<CatalogItem> = emptyList()) {
    private val ingredientNames = ingredients.associate { it.id to it.name }
    private val toolNames = tools.associate { it.id to it.name }

    fun items(kind: ItemKind): List<CatalogItem> = if (kind == ItemKind.Ingredient) ingredients else tools

    fun name(kind: ItemKind, id: Long): String =
        (if (kind == ItemKind.Ingredient) ingredientNames else toolNames)[id] ?: "#$id"
}

private val combining = Regex("[̀-ͯ]")
private val nonSlug = Regex("[^a-z0-9]+")
private val edgeDashes = Regex("^-+|-+$")
private val nonAscii = Regex("[\u0080-￿]")

/**
 * ASCII slug for the catalog API (`[a-z0-9]+(-[a-z0-9]+)*`). Accents fold to plain letters.
 * Letters with no ASCII form are dropped, so a short hash of the whole name keeps the slug
 * non-empty and distinct. Must match the web's `slugify` so both create the same slugs.
 */
fun slugify(name: String): String {
    val folded = foldAccents(name.trim().lowercase())
    val ascii = folded.replace(nonSlug, "-").replace(edgeDashes, "")
    if (!nonAscii.containsMatchIn(folded)) return ascii
    return if (ascii.isNotEmpty()) "$ascii-${nameHash(folded)}" else "item-${nameHash(folded)}"
}

/** NFKD-and-strip for the Latin letters a recipe is likely to use; common code has no Normalizer. */
internal fun foldAccents(text: String): String {
    val builder = StringBuilder(text.length)
    for (char in text) builder.append(latinFold[char] ?: char.toString())
    return builder.toString().replace(combining, "")
}

private val latinFold: Map<Char, String> = buildMap {
    fun map(base: String, accented: String) {
        for (it in accented) this@buildMap[it] = base
    }
    map("a", "àáâãäåāăą")
    map("c", "çćĉċč")
    map("d", "ď")
    map("e", "èéêëēĕėęě")
    map("g", "ĝğġģ")
    map("h", "ĥ")
    map("i", "ìíîïĩīĭįı")
    map("j", "ĵ")
    map("k", "ķ")
    map("l", "ĺļľ")
    map("n", "ñńņňŉ")
    map("o", "òóôõöōŏő")
    map("r", "ŕŗř")
    map("s", "śŝşš")
    map("t", "ţť")
    map("u", "ùúûüũūŭůűų")
    map("w", "ŵ")
    map("y", "ýÿŷ")
    map("z", "źżž")
}

/** FNV-1a over the UTF-16 code units, in base 36. Stable across sessions and equal to the web's. */
internal fun nameHash(text: String): String {
    var hash = 0x811c9dc5u
    for (char in text) {
        hash = hash xor char.code.toUInt()
        hash *= 0x01000193u
    }
    return hash.toString(36)
}
