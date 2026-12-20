package com.bieniucieniu.cookbook.mobile.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToOneOrNull
import app.cash.sqldelight.db.SqlDriver
import com.bieniucieniu.cookbook.api.CookbookJson
import com.bieniucieniu.cookbook.mobile.cache.CookbookCache
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlin.time.Clock

/** Platform SQLite driver for [CookbookCache]: Android `AndroidSqliteDriver`, iOS `NativeSqliteDriver`. */
expect class CacheDriverFactory {
    fun create(): SqlDriver
}

/** A cached API model and when it was fetched (epoch milliseconds). */
data class Cached<T>(val value: T, val fetchedAt: Long)

fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()

/**
 * JSON rows keyed by (kind, key). The Store5 source of truth for every store in [Stores], so
 * the generated models stay the schema and nothing is mapped twice.
 */
class Cache(driver: SqlDriver, private val io: CoroutineDispatcher = Dispatchers.IO) {
    private val queries = CookbookCache(driver).cacheQueries

    // SQLDelight re-runs every query on any write to the table; only decode when this row changed.
    fun <T> observe(kind: String, key: String, serializer: KSerializer<T>): Flow<Cached<T>?> =
        queries.get(kind, key).asFlow().mapToOneOrNull(io).distinctUntilChanged().map { row ->
            row?.let { Cached(CookbookJson.decodeFromString(serializer, it.json), it.fetched_at) }
        }

    suspend fun <T> write(kind: String, key: String, serializer: KSerializer<T>, value: Cached<T>) = withContext(io) {
        queries.put(kind, key, CookbookJson.encodeToString(serializer, value.value), value.fetchedAt)
    }

    suspend fun remove(kind: String, key: String) = withContext(io) { queries.remove(kind, key) }

    suspend fun clearKind(kind: String) = withContext(io) { queries.clearKind(kind) }

    /** Sign-out: nothing one account cached stays for the next. */
    suspend fun clearAll() = withContext(io) { queries.clearAll() }

    fun pref(key: String): Flow<String?> = queries.prefGet(key).asFlow().mapToOneOrNull(io)

    suspend fun setPref(key: String, value: String?) = withContext(io) {
        if (value == null) queries.prefRemove(key) else queries.prefPut(key, value)
    }
}
