package com.bieniucieniu.cookbook.mobile.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.bieniucieniu.cookbook.mobile.cache.CookbookCache
import com.bieniucieniu.cookbook.mobile.domain.RecipeDraft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The Store5 source of truth on an in-memory SQLite database. */
class CacheTest {
    private fun cache(): Cache {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        CookbookCache.Schema.create(driver)
        return Cache(driver, Dispatchers.Unconfined)
    }

    @Test
    fun writesAndStreamsJsonRows() = runTest {
        val cache = cache()
        val serializer = ListSerializer(String.serializer())
        assertNull(cache.observe("recipes", "all", serializer).first())
        cache.write("recipes", "all", serializer, Cached(listOf("Eggs on toast"), 42))
        assertEquals(Cached(listOf("Eggs on toast"), 42L), cache.observe("recipes", "all", serializer).first())
        cache.clearAll()
        assertNull(cache.observe("recipes", "all", serializer).first())
    }

    @Test
    fun clearAllKeepsPreferences() = runTest {
        val cache = cache()
        cache.setPref("theme", "Dark")
        cache.clearAll()
        assertEquals("Dark", cache.pref("theme").first())
    }

    @Test
    fun draftsRoundTripPerRecipe() = runTest {
        val cache = cache()
        val prefs = Prefs(cache, this.backgroundScope)
        prefs.saveDraft(7, RecipeDraft(title = "Soup"))
        assertEquals("Soup", prefs.draft(7)?.title)
        assertNull(prefs.draft(null))
        prefs.saveDraft(7, null)
        assertNull(prefs.draft(7))
    }
}
