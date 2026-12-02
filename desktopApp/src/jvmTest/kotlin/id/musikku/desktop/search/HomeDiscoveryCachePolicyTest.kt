package id.musikku.desktop.search

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HomeDiscoveryCachePolicyTest {
    @Test
    fun acceptsFreshCacheInsideFifteenMinuteWindow() {
        val cachedAt = 1_000_000L

        assertTrue(isHomeDiscoveryCacheFresh(cachedAt, cachedAt))
        assertTrue(isHomeDiscoveryCacheFresh(cachedAt + 60_000L, cachedAt))
        assertTrue(isHomeDiscoveryCacheFresh(
            cachedAt + HOME_DISCOVERY_CACHE_TTL_MILLIS - 1L,
            cachedAt,
        ))
    }

    @Test
    fun expiresCacheAtFifteenMinuteBoundary() {
        val cachedAt = 1_000_000L

        assertFalse(isHomeDiscoveryCacheFresh(
            cachedAt + HOME_DISCOVERY_CACHE_TTL_MILLIS,
            cachedAt,
        ))
    }

    @Test
    fun rejectsMissingOrFutureCacheTimestamps() {
        assertFalse(isHomeDiscoveryCacheFresh(nowMillis = 10_000L, cachedAtMillis = 0L))
        assertFalse(isHomeDiscoveryCacheFresh(nowMillis = 10_000L, cachedAtMillis = 11_000L))
    }
}
