package id.musikku.desktop.playback

/**
 * A resolved YouTube media URL is a short-lived capability: never persist it
 * and never expose it in logs or UI. This cache is process-local only.
 */
internal class ResolvedYouTubeAudio(
    val videoId: String,
    val url: String,
    val headers: Map<String, String>,
    val bitrate: Int?,
    val mimeType: String?,
    internal val cacheUntilEpochMs: Long,
) {
    override fun toString(): String =
        "ResolvedYouTubeAudio(videoId=$videoId, url=redacted, headerCount=${headers.size}, bitrate=$bitrate, mimeType=$mimeType)"
}

internal class StreamUrlCache(
    private val maxEntries: Int = 64,
    private val nowEpochMs: () -> Long = System::currentTimeMillis,
) {
    private val entries = LinkedHashMap<String, ResolvedYouTubeAudio>()

    init {
        require(maxEntries > 0) { "maxEntries must be greater than zero" }
    }

    @Synchronized
    fun get(videoId: String): ResolvedYouTubeAudio? {
        val entry = entries[videoId] ?: return null
        if (nowEpochMs() >= entry.cacheUntilEpochMs) {
            entries.remove(videoId)
            return null
        }
        // Refresh insertion order for a simple bounded LRU.
        entries.remove(videoId)
        entries[videoId] = entry
        return entry
    }

    @Synchronized
    fun put(entry: ResolvedYouTubeAudio) {
        if (entry.cacheUntilEpochMs <= nowEpochMs()) return
        entries.remove(entry.videoId)
        entries[entry.videoId] = entry
        while (entries.size > maxEntries) {
            val oldestKey = entries.keys.firstOrNull() ?: break
            entries.remove(oldestKey)
        }
    }

    @Synchronized
    fun invalidate(videoId: String) {
        entries.remove(videoId)
    }

    @Synchronized
    fun clear() {
        entries.clear()
    }
}
