package id.musikku.desktop.spotify

import id.musikku.desktop.search.MusicSearchEntry
import id.musikku.desktop.search.MusicSearchFilter
import id.musikku.desktop.search.YouTubeMusicSearchRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlin.coroutines.cancellation.CancellationException
import java.util.concurrent.atomic.AtomicInteger

object SpotifyPlaylistImporter {
    private val manualMatches by lazy { SpotifyManualMatchStore() }

    suspend fun importPlaylist(
        input: String,
        onProgress: (completed: Int, total: Int) -> Unit = { _, _ -> },
    ): SpotifyPlaylistImport {
        val playlistId = SpotifyPlaylistRepository.extractPlaylistId(input)
            ?: throw IllegalArgumentException("Masukkan link playlist Spotify yang valid.")
        val page = SpotifyPlaylistRepository.fetch(input)
        val sources = page.tracks.distinctBy { it.cacheKey }
        require(sources.isNotEmpty()) { "Playlist Spotify ini tidak memiliki lagu yang dapat diimpor." }

        val completed = AtomicInteger(0)
        val limiter = Semaphore(4)
        val imported = coroutineScope {
            val searchCache = SpotifyImportSearchCache(this)
            sources.map { source ->
                async {
                    limiter.withPermit {
                        val manual = manualMatches.get(source.cacheKey)
                        val resolution = if (manual != null) {
                            manual to false
                        } else {
                            resolveAutomatically(source, searchCache)
                        }
                        onProgress(completed.incrementAndGet(), sources.size)
                        SpotifyImportedItem(
                            source = source,
                            matchedTrack = resolution.first,
                            manualMatch = manual != null,
                            lookupFailed = resolution.second,
                        )
                    }
                }
            }.map { it.await() }
        }

        // Spotify may list remixes/edits that resolve to the same YouTube upload.
        // Keep the first match and leave later rows unresolved instead of duplicating it.
        val usedVideoIds = HashSet<String>()
        val uniqueItems = imported.map { item ->
            val videoId = item.matchedTrack?.videoId?.trim().orEmpty()
            if (videoId.isNotEmpty() && !usedVideoIds.add(videoId)) {
                item.copy(matchedTrack = null, duplicateMatch = true)
            } else {
                item
            }
        }

        return SpotifyPlaylistImport(
            playlistId = playlistId,
            title = page.title,
            description = page.description,
            thumbnailUrl = page.thumbnailUrl,
            totalTracks = page.totalTracks,
            items = uniqueItems,
        )
    }

    suspend fun searchReplacementCandidates(
        source: SpotifySourceTrack,
    ): List<MusicSearchEntry.Track> {
        val candidates = linkedMapOf<String, MusicSearchEntry.Track>()
        var lastFailure: Exception? = null
        for (query in searchQueries(source)) {
            try {
                val page = YouTubeMusicSearchRepository.search(query, MusicSearchFilter.SONGS)
                page.entries.filterIsInstance<MusicSearchEntry.Track>().forEach { track ->
                    candidates.putIfAbsent(track.videoId, track)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                lastFailure = error
            }
            if (candidates.size >= 20) break
        }
        if (candidates.isEmpty() && lastFailure != null) throw lastFailure
        return SpotifyTrackMatcher.rankCandidates(source, candidates.values.toList()).take(15)
    }

    fun reloadManualMatches() {
        manualMatches.reload()
    }

    fun rememberManualMatch(
        source: SpotifySourceTrack,
        track: MusicSearchEntry.Track,
    ) {
        require(track.videoId.isNotBlank()) { "Pilihan lagu YouTube Music tidak valid." }
        manualMatches.put(source.cacheKey, track)
    }

    fun close() {
        SpotifyPlaylistRepository.close()
    }

    private suspend fun resolveAutomatically(
        source: SpotifySourceTrack,
        searchCache: SpotifyImportSearchCache,
    ): Pair<MusicSearchEntry.Track?, Boolean> {
        val candidates = linkedMapOf<String, MusicSearchEntry.Track>()
        var lookupFailed = false

        for (query in searchQueries(source)) {
            val result = searchCache.search(query)
            result.fold(
                onSuccess = { tracks ->
                    tracks.forEach { candidates.putIfAbsent(it.videoId, it) }
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    lookupFailed = true
                },
            )

            val confident = SpotifyTrackMatcher.bestMatch(source, candidates.values.toList())
            if (confident != null && source.artistCredits.size <= 1) return confident to false
        }
        return SpotifyTrackMatcher.bestMatch(source, candidates.values.toList()) to lookupFailed
    }

    private fun searchQueries(source: SpotifySourceTrack): List<String> {
        val title = source.title.trim()
        val credits = source.artistCredits
            .map(String::trim)
            .filter(String::isNotBlank)
            .distinct()
        val primary = source.leadArtist?.takeIf(String::isNotBlank)
            ?: credits.firstOrNull()
            ?: source.artist.trim()
        val queries = linkedSetOf<String>()
        queries += primary + " " + title
        credits.drop(1).take(3).forEach { queries += it + " " + title }
        source.album?.takeIf(String::isNotBlank)?.let { queries += primary + " " + title + " " + it }
        queries += title + " " + source.artist
        queries += title
        return queries.map { it.replace(Regex("\\s+"), " ").trim() }
            .filter(String::isNotBlank)
            .distinct()
            .take(MAX_AUTOMATIC_QUERIES)
    }

    private class SpotifyImportSearchCache(
        private val scope: CoroutineScope,
    ) {
        private val lock = Mutex()
        private val requests = HashMap<String, Deferred<Result<List<MusicSearchEntry.Track>>>>()

        suspend fun search(query: String): Result<List<MusicSearchEntry.Track>> {
            val key = query.lowercase().replace(Regex("\\s+"), " ").trim()
            if (key.isEmpty()) return Result.success(emptyList())

            val request = lock.withLock {
                requests[key] ?: scope.async {
                    try {
                        val page = YouTubeMusicSearchRepository.search(query, MusicSearchFilter.SONGS)
                        Result.success(page.entries.filterIsInstance<MusicSearchEntry.Track>())
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        Result.failure(error)
                    }
                }.also { requests[key] = it }
            }

            val result = request.await()
            if (result.isFailure) {
                lock.withLock {
                    if (requests[key] === request) requests.remove(key)
                }
            }
            return result
        }
    }

    private const val MAX_AUTOMATIC_QUERIES = 7
}
