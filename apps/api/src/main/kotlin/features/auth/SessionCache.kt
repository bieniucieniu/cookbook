package com.bieniucieniu.cookbook.features.auth

import io.micronaut.context.annotation.Value
import jakarta.inject.Inject
import jakarta.inject.Singleton
import java.util.concurrent.ConcurrentHashMap

private const val MAX_ENTRIES = 10_000

/**
 * In-process cache of session rows by token hash, so a signed-in request skips the session query.
 * [AuthRepository] fills it on read and invalidates it on delete, so logout on this instance takes effect at
 * once. The TTL (`SESSION_CACHE_SECONDS`, 0 = off) only bounds how long a row deleted outside the API (or by
 * another replica: the chart runs one) keeps working. Expiry is still checked against the cached `expiresAt`.
 */
@Singleton
class SessionCache internal constructor(private val ttlMillis: Long, private val now: () -> Long) {
    @Inject
    constructor(@Value("\${cookbook.auth.session-cache-seconds}") ttlSeconds: String) :
        this((ttlSeconds.toLongOrNull() ?: 60L) * 1000, System::currentTimeMillis)

    /** [session] null = tombstone: the row was deleted, so a read that raced the delete must not re-cache it. */
    private class Entry(val session: LocalSession?, val at: Long)

    private val entries = ConcurrentHashMap<String, Entry>()

    private val enabled get() = ttlMillis > 0

    private fun Entry.fresh(time: Long) = time - at < ttlMillis

    fun get(tokenHash: String): LocalSession? {
        if (!enabled) return null
        val entry = entries[tokenHash] ?: return null
        if (!entry.fresh(now())) {
            entries.remove(tokenHash, entry)
            return null
        }
        return entry.session
    }

    fun put(tokenHash: String, session: LocalSession) {
        if (!enabled) return
        val time = now()
        if (entries.size >= MAX_ENTRIES) {
            entries.values.removeIf { !it.fresh(time) }
            if (entries.size >= MAX_ENTRIES) entries.clear()
        }
        entries.compute(tokenHash) { _, current ->
            if (current != null && current.session == null && current.fresh(time)) current else Entry(session, time)
        }
    }

    fun invalidate(tokenHash: String) {
        if (!enabled) return
        entries[tokenHash] = Entry(null, now())
    }
}
