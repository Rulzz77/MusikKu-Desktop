package id.musikku.desktop.playback

import id.musikku.desktop.library.DesktopSavedTrack
import id.musikku.desktop.search.MusicSearchEntry
import java.io.File
import kotlin.random.Random

enum class PlaybackSource {
    YOUTUBE_MUSIC,
    LOCAL_FILE,
}

enum class PlaybackRepeatMode {
    OFF,
    ALL,
    ONE,
}

data class PlaybackQueueItem(
    val id: String,
    val title: String,
    val artist: String,
    val durationText: String?,
    val source: PlaybackSource,
    val sourceId: String,
    val artworkUrl: String? = null,
)

data class PlaybackQueueSnapshot(
    val queue: List<PlaybackQueueItem>,
    val history: List<PlaybackQueueItem>,
    val currentId: String?,
    val shuffleEnabled: Boolean,
    val repeatMode: PlaybackRepeatMode,
) {
    val current: PlaybackQueueItem?
        get() = queue.firstOrNull()?.takeIf { it.id == currentId }

    val upcoming: List<PlaybackQueueItem>
        get() = queue.filterNot { it.id == currentId }

    val canPlayNext: Boolean
        get() = upcoming.isNotEmpty() ||
            (repeatMode == PlaybackRepeatMode.ALL && (history.isNotEmpty() || currentId != null)) ||
            (currentId == null && queue.isNotEmpty())
}

class PlaybackQueueController(
    private val random: Random = Random.Default,
) {
    private val queue = mutableListOf<PlaybackQueueItem>()
    private val history = mutableListOf<PlaybackQueueItem>()

    private var currentId: String? = null
    var shuffleEnabled: Boolean = false
        private set
    var repeatMode: PlaybackRepeatMode = PlaybackRepeatMode.OFF
        private set

    fun snapshot(): PlaybackQueueSnapshot = PlaybackQueueSnapshot(
        queue = queue.toList(),
        history = history.toList(),
        currentId = currentId,
        shuffleEnabled = shuffleEnabled,
        repeatMode = repeatMode,
    )

    fun enqueue(item: PlaybackQueueItem): Boolean {
        if (queue.any { it.id == item.id }) return false
        queue.add(item)
        return true
    }

    fun enqueueNext(item: PlaybackQueueItem): Boolean {
        if (queue.any { it.id == item.id }) return false
        val insertAt = if (currentId == null) 0 else 1
        queue.add(insertAt.coerceAtMost(queue.size), item)
        return true
    }

    fun play(item: PlaybackQueueItem): PlaybackQueueItem {
        val current = current()
        if (current?.id == item.id) return current

        if (current != null) {
            rememberPlayed(current)
            queue.removeAll { it.id == current.id }
        }

        val existingIndex = queue.indexOfFirst { it.id == item.id }
        val selected = if (existingIndex >= 0) queue.removeAt(existingIndex) else item
        queue.add(0, selected)
        currentId = selected.id
        return selected
    }

    fun playAt(index: Int): PlaybackQueueItem? {
        val item = queue.getOrNull(index) ?: return null
        return play(item)
    }

    /**
     * Selects a candidate for crossfade without mutating queue/history. In shuffle mode
     * the selected item is random, but the caller must later commit this exact ID so a
     * second random draw cannot promote a different track from the one already prepared.
     * Repeat One intentionally keeps its normal single-track behavior.
     */
    fun nextForCrossfadePreview(): PlaybackQueueItem? {
        if (repeatMode == PlaybackRepeatMode.ONE) return null
        val current = current() ?: return null
        val upcoming = queue.filterNot { it.id == current.id }
        if (upcoming.isNotEmpty()) {
            return upcoming[if (shuffleEnabled && upcoming.size > 1) random.nextInt(upcoming.size) else 0]
        }
        if (repeatMode == PlaybackRepeatMode.ALL) {
            val previousTracks = history.filterNot { it.id == current.id }
            if (previousTracks.isNotEmpty()) {
                return previousTracks[
                    if (shuffleEnabled && previousTracks.size > 1) random.nextInt(previousTracks.size) else 0
                ]
            }
        }
        return null
    }

    /** Commits the exact item that was prepared, only if it is still eligible. */
    fun advanceToCrossfadeItem(expectedItemId: String): PlaybackQueueItem? {
        if (repeatMode == PlaybackRepeatMode.ONE) return null
        val current = current() ?: return null

        val upcomingIndex = queue.indexOfFirst { it.id == expectedItemId && it.id != current.id }
        val selected = if (upcomingIndex >= 0) {
            queue.removeAt(upcomingIndex)
        } else if (repeatMode == PlaybackRepeatMode.ALL) {
            val historyIndex = history.indexOfFirst { it.id == expectedItemId && it.id != current.id }
            if (historyIndex < 0) return null
            history.removeAt(historyIndex)
        } else {
            return null
        }

        rememberPlayed(current)
        queue.removeAll { it.id == current.id }
        queue.add(0, selected)
        currentId = selected.id
        return selected
    }

    /**
     * Advances to the next item. Automatic advancement honors Repeat One;
     * a manual Next always skips to another queued item when one exists.
     */
    fun next(autoAdvance: Boolean): PlaybackQueueItem? {
        val current = current()

        if (current == null) {
            if (queue.isNotEmpty()) {
                val selectedIndex = if (shuffleEnabled && queue.size > 1) {
                    random.nextInt(queue.size)
                } else {
                    0
                }
                val selected = queue.removeAt(selectedIndex)
                queue.add(0, selected)
                currentId = selected.id
                return selected
            }
            return takeRepeatTrack()?.also {
                queue.add(0, it)
                currentId = it.id
            }
        }

        if (autoAdvance && repeatMode == PlaybackRepeatMode.ONE) {
            return current
        }

        val upcoming = queue.filterNot { it.id == current.id }
        if (upcoming.isNotEmpty()) {
            val selected = if (shuffleEnabled && upcoming.size > 1) {
                upcoming[random.nextInt(upcoming.size)]
            } else {
                upcoming.first()
            }

            rememberPlayed(current)
            queue.removeAll { it.id == current.id }
            val selectedIndex = queue.indexOfFirst { it.id == selected.id }
            if (selectedIndex > 0) {
                queue.add(0, queue.removeAt(selectedIndex))
            }
            currentId = selected.id
            return selected
        }

        if (repeatMode == PlaybackRepeatMode.ALL) {
            val repeated = takeRepeatTrack()
            if (repeated == null && !autoAdvance) return null
            val nextTrack = repeated ?: current
            if (nextTrack.id != current.id) rememberPlayed(current)
            queue.removeAll { it.id == current.id }
            queue.add(0, nextTrack)
            currentId = nextTrack.id
            return nextTrack
        }

        if (autoAdvance) {
            rememberPlayed(current)
            queue.removeAll { it.id == current.id }
            currentId = null
        }
        return null
    }

    fun previous(): PlaybackQueueItem? {
        if (history.isEmpty()) return null

        val previous = history.removeAt(history.lastIndex)
        val current = current()
        if (current != null && current.id != previous.id) {
            queue.removeAll { it.id == current.id }
        }
        queue.removeAll { it.id == previous.id }
        queue.add(0, previous)
        if (current != null && current.id != previous.id) {
            queue.add(1, current)
        }
        currentId = previous.id
        return previous
    }

    fun removeUpcoming(itemId: String): Boolean {
        if (itemId == currentId) return false
        return queue.removeAll { it.id == itemId }
    }

    fun clearUpcoming() {
        if (currentId == null) {
            queue.clear()
        } else {
            queue.removeAll { it.id != currentId }
        }
    }

    fun toggleShuffle(): Boolean {
        shuffleEnabled = !shuffleEnabled
        return shuffleEnabled
    }

    fun cycleRepeatMode(): PlaybackRepeatMode {
        repeatMode = when (repeatMode) {
            PlaybackRepeatMode.OFF -> PlaybackRepeatMode.ALL
            PlaybackRepeatMode.ALL -> PlaybackRepeatMode.ONE
            PlaybackRepeatMode.ONE -> PlaybackRepeatMode.OFF
        }
        return repeatMode
    }

    private fun current(): PlaybackQueueItem? =
        queue.firstOrNull()?.takeIf { it.id == currentId }

    private fun takeRepeatTrack(): PlaybackQueueItem? {
        if (repeatMode != PlaybackRepeatMode.ALL || history.isEmpty()) return null
        val selectedIndex = if (shuffleEnabled && history.size > 1) {
            random.nextInt(history.size)
        } else {
            0
        }
        return history.removeAt(selectedIndex)
    }

    private fun rememberPlayed(item: PlaybackQueueItem) {
        if (history.lastOrNull()?.id != item.id) {
            history.add(item)
        }
        if (history.size > MAX_HISTORY) {
            history.removeAt(0)
        }
    }

    private companion object {
        const val MAX_HISTORY = 100
    }
}

private fun isSafeArtworkImageUrlForQueue(raw: String): Boolean =
    runCatching {
        val uri = java.net.URI(raw)
        uri.scheme.equals("https", ignoreCase = true) &&
            !uri.host.isNullOrBlank() &&
            uri.userInfo == null &&
            uri.port in setOf(-1, 443) &&
            listOf(".jpg", ".jpeg", ".png", ".webp").any {
                uri.path.orEmpty().endsWith(it, ignoreCase = true)
            }
    }.getOrDefault(false)

fun MusicSearchEntry.Track.toPlaybackQueueItem(): PlaybackQueueItem = PlaybackQueueItem(
    id = "youtube:" + videoId,
    title = title,
    artist = artist,
    durationText = durationText,
    source = PlaybackSource.YOUTUBE_MUSIC,
    sourceId = videoId,
    artworkUrl = thumbnailUrl?.takeIf(::isSafeArtworkImageUrlForQueue),
)

fun DesktopSavedTrack.toPlaybackQueueItem(): PlaybackQueueItem {
    val youtubeId = videoId?.takeIf(String::isNotBlank)
    if (youtubeId != null) {
        return PlaybackQueueItem(
            id = "youtube:$youtubeId",
            title = title,
            artist = artist,
            durationText = durationText,
            source = PlaybackSource.YOUTUBE_MUSIC,
            sourceId = youtubeId,
            artworkUrl = youtubeId.takeIf { it.matches(Regex("[A-Za-z0-9_-]{6,32}")) }
                ?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" },
        )
    }

    val file = File(requireNotNull(localPath))
    return file.toPlaybackQueueItem().copy(
        title = title,
        artist = artist,
        durationText = durationText,
    )
}

fun File.toPlaybackQueueItem(): PlaybackQueueItem {
    val normalizedPath = runCatching { canonicalFile.absolutePath }
        .getOrElse { absoluteFile.toPath().normalize().toFile().absolutePath }
    return PlaybackQueueItem(
        id = "file:" + normalizedPath.lowercase(),
        title = nameWithoutExtension.ifBlank { name },
        artist = "File lokal",
        durationText = null,
        source = PlaybackSource.LOCAL_FILE,
        sourceId = normalizedPath,
    )
}
