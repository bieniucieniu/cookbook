package com.bieniucieniu.cookbook.mobile.data

import com.bieniucieniu.cookbook.api.CookbookJson
import com.bieniucieniu.cookbook.mobile.domain.RecipeDraft
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class ThemeChoice { System, Light, Dark }

/** Text size steps, as on the web's reading menu. */
enum class TextScale(val factor: Float, val label: String) { Normal(1f, "Default"), Large(1.125f, "Large"), Larger(1.25f, "Larger") }

/** Device-local settings, stored in the cache database's `pref` table. */
class Prefs(private val cache: Cache, private val scope: CoroutineScope) {
    val theme: StateFlow<ThemeChoice> = cache.pref(THEME)
        .map { value -> ThemeChoice.entries.firstOrNull { it.name == value } ?: ThemeChoice.System }
        .stateIn(scope, SharingStarted.Eagerly, ThemeChoice.System)

    val textScale: StateFlow<TextScale> = cache.pref(TEXT_SCALE)
        .map { value -> TextScale.entries.firstOrNull { it.name == value } ?: TextScale.Normal }
        .stateIn(scope, SharingStarted.Eagerly, TextScale.Normal)

    /** "At the same time" steps shown side by side instead of stacked. */
    val sideBySide: StateFlow<Boolean> = cache.pref(SIDE_BY_SIDE)
        .map { it == "true" }
        .stateIn(scope, SharingStarted.Eagerly, false)

    fun setTheme(choice: ThemeChoice) = scope.launch { cache.setPref(THEME, choice.name) }

    fun setTextScale(scale: TextScale) = scope.launch { cache.setPref(TEXT_SCALE, scale.name) }

    fun setSideBySide(on: Boolean) = scope.launch { cache.setPref(SIDE_BY_SIDE, on.toString()) }

    /** Editor autosave, keyed `draft:<id|new>` like the web's localStorage key. */
    suspend fun draft(recipeId: Long?): RecipeDraft? = cache.pref(draftKey(recipeId)).first()?.let {
        try {
            CookbookJson.decodeFromString(RecipeDraft.serializer(), it)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun saveDraft(recipeId: Long?, draft: RecipeDraft?) =
        cache.setPref(draftKey(recipeId), draft?.let { CookbookJson.encodeToString(RecipeDraft.serializer(), it) })

    private fun draftKey(recipeId: Long?) = "draft:${recipeId ?: "new"}"

    private companion object {
        const val THEME = "theme"
        const val TEXT_SCALE = "reading"
        const val SIDE_BY_SIDE = "side-by-side"
    }
}
