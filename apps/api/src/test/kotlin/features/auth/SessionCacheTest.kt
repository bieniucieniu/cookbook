package com.bieniucieniu.cookbook.features.auth

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SessionCacheTest {
    private var time = 1_000L
    private val session = LocalSession(userId = 7, expiresAt = 9_999, workosSessionId = null)

    private fun cache(ttlMillis: Long = 60_000) = SessionCache(ttlMillis) { time }

    @Test
    fun servesFreshEntriesAndDropsStaleOnes() {
        val cache = cache()
        cache.put("h", session)
        time += 59_999
        assertEquals(session, cache.get("h"))
        time += 1
        assertNull(cache.get("h"))
    }

    @Test
    fun invalidateBlocksARacingReadFromRecaching() {
        val cache = cache()
        cache.put("h", session)
        cache.invalidate("h")
        assertNull(cache.get("h"))
        // A request that read the row before the delete tries to cache it afterwards.
        cache.put("h", session)
        assertNull(cache.get("h"))
        // Once the tombstone is stale, a later read may cache again.
        time += 60_000
        cache.put("h", session)
        assertEquals(session, cache.get("h"))
    }

    @Test
    fun zeroTtlDisablesTheCache() {
        val cache = cache(ttlMillis = 0)
        cache.put("h", session)
        assertNull(cache.get("h"))
    }
}
