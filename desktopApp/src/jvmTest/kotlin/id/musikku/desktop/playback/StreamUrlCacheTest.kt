package id.musikku.desktop.playback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class StreamUrlCacheTest {
    @Test
    fun returnsCachedUrlUntilItsExpiry() {
        var now = 1_000L
        val cache = StreamUrlCache(nowEpochMs = { now })
        val stream = stream(cacheUntil = 2_000L)

        cache.put(stream)
        assertSame(stream, cache.get("abcdefghijk"))

        now = 2_000L
        assertNull(cache.get("abcdefghijk"))
    }

    @Test
    fun ignoresAlreadyExpiredEntries() {
        var now = 5_000L
        val cache = StreamUrlCache(nowEpochMs = { now })
        cache.put(stream(cacheUntil = 4_999L))

        assertNull(cache.get("abcdefghijk"))
    }

    @Test
    fun invalidationForcesFreshResolution() {
        val cache = StreamUrlCache(nowEpochMs = { 1_000L })
        cache.put(stream(cacheUntil = 10_000L))

        cache.invalidate("abcdefghijk")

        assertNull(cache.get("abcdefghijk"))
    }

    @Test
    fun evictsLeastRecentlyUsedEntryWhenCapacityIsReached() {
        val cache = StreamUrlCache(maxEntries = 2, nowEpochMs = { 1_000L })
        cache.put(stream("abcdefghijk", 10_000L))
        cache.put(stream("lmnopqrstuv", 10_000L))
        cache.get("abcdefghijk")
        cache.put(stream("wxyz1234567", 10_000L))

        assertEquals("abcdefghijk", cache.get("abcdefghijk")?.videoId)
        assertNull(cache.get("lmnopqrstuv"))
        assertEquals("wxyz1234567", cache.get("wxyz1234567")?.videoId)
    }

    private fun stream(
        videoId: String = "abcdefghijk",
        cacheUntil: Long,
    ) = ResolvedYouTubeAudio(
        videoId = videoId,
        url = "https://rr1.googlevideo.com/audio",
        headers = mapOf("User-Agent" to "test"),
        bitrate = 128_000,
        mimeType = "audio/mp4",
        cacheUntilEpochMs = cacheUntil,
    )
}
