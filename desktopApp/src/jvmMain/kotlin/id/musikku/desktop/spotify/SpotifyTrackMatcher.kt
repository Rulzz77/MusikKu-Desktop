package id.musikku.desktop.spotify

import id.musikku.desktop.search.MusicSearchEntry

internal object SpotifyTrackMatcher {
    private val packagingWords = Regex(
        """\b(official|audio|video|lyrics|lyric|visualizer|visualiser|hd|4k)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val versionMarkers = listOf(
        "live", "acoustic", "remix", "slowed", "sped up", "instrumental",
        "karaoke", "cover", "nightcore", "extended", "demo", "session",
        "unplugged", "mashup", "reverb",
    )

    fun bestMatch(
        source: SpotifySourceTrack,
        candidates: List<MusicSearchEntry.Track>,
    ): MusicSearchEntry.Track? {
        val ranked = candidates.mapNotNull { candidate ->
            score(source, candidate)?.let { candidate to it }
        }.sortedByDescending { it.second }
        val best = ranked.firstOrNull() ?: return null
        val second = ranked.getOrNull(1)
        if (second != null && best.first.videoId != second.first.videoId &&
            best.second - second.second < AMBIGUITY_MARGIN
        ) return null
        return best.first
    }

    fun score(source: SpotifySourceTrack, candidate: MusicSearchEntry.Track): Double? {
        val sourceTitle = normalizedTitle(source.title)
        val candidateTitle = normalizedCandidateTitle(source, candidate.title)
        if (sourceTitle.isBlank() || candidateTitle.isBlank()) return null
        if (versionMarkers(source.title) != versionMarkers(candidate.title)) return null

        val titleScore = titleSimilarity(sourceTitle, candidateTitle)
        if (titleScore < MIN_TITLE_SIMILARITY) return null

        val credits = source.artistCredits.ifEmpty {
            listOfNotNull(source.leadArtist).ifEmpty { listOf(source.artist) }
        }.map(::normalizeImportText).filter(String::isNotBlank).distinct()
        val byline = normalizeImportText(candidate.artist)
        val artistScore = credits.maxOfOrNull { credit ->
            phraseSimilarity(credit, byline)
        } ?: 0.0
        if (artistScore < MIN_ARTIST_SIMILARITY) return null

        val expectedDuration = source.durationMs?.takeIf { it > 0L }?.div(1_000L)
        val actualDuration = parseDuration(candidate.durationText)
        val durationScore = when {
            expectedDuration == null || actualDuration == null -> 0.70
            kotlin.math.abs(expectedDuration - actualDuration) <= 3L -> 1.0
            kotlin.math.abs(expectedDuration - actualDuration) <= 7L -> 0.90
            kotlin.math.abs(expectedDuration - actualDuration) <= 12L -> 0.78
            else -> return null
        }

        val total = titleScore * 0.62 + artistScore * 0.25 + durationScore * 0.13
        return total.takeIf { it >= MIN_TOTAL_SCORE }
    }

    fun rankCandidates(
        source: SpotifySourceTrack,
        candidates: List<MusicSearchEntry.Track>,
    ): List<MusicSearchEntry.Track> = candidates
        .distinctBy { it.videoId }
        .mapNotNull { track ->
            val confidence = score(source, track) ?: relaxedManualScore(source, track)
            confidence.takeIf { it >= MIN_MANUAL_CANDIDATE_SCORE }?.let { track to it }
        }
        .sortedByDescending { it.second }
        .map { it.first }

    private fun relaxedManualScore(
        source: SpotifySourceTrack,
        candidate: MusicSearchEntry.Track,
    ): Double {
        val sourceTitle = normalizedTitle(source.title)
        val candidateTitle = normalizedCandidateTitle(source, candidate.title)
        val titleScore = titleSimilarity(sourceTitle, candidateTitle)
        val credits = source.artistCredits.ifEmpty {
            listOfNotNull(source.leadArtist).ifEmpty { listOf(source.artist) }
        }.map(::normalizeImportText)
        val artistScore = credits.maxOfOrNull {
            phraseSimilarity(it, normalizeImportText(candidate.artist))
        } ?: 0.0
        return titleScore * 0.65 + artistScore * 0.35
    }

    private fun normalizedTitle(value: String): String =
        normalizeImportText(value.replace(packagingWords, " "))

    private fun normalizedCandidateTitle(
        source: SpotifySourceTrack,
        candidateTitle: String,
    ): String {
        var normalized = normalizedTitle(candidateTitle)
        val credits = source.artistCredits.ifEmpty {
            listOfNotNull(source.leadArtist).ifEmpty { listOf(source.artist) }
        }.map(::normalizeImportText).filter(String::isNotBlank).distinct()
        credits.forEach { credit ->
            if (normalized.startsWith(credit + " ")) normalized = normalized.removePrefix(credit + " ").trim()
            if (normalized.endsWith(" " + credit)) normalized = normalized.removeSuffix(" " + credit).trim()
        }
        return normalized
    }

    private fun versionMarkers(value: String): Set<String> {
        val normalized = normalizeImportText(value)
        return versionMarkers.filterTo(mutableSetOf()) { marker ->
            Regex("(^| )" + Regex.escape(marker) + "($| )").containsMatchIn(normalized)
        }
    }

    private fun titleSimilarity(left: String, right: String): Double {
        if (left == right) return 1.0
        val leftTokens = left.split(' ').filter(String::isNotBlank).toSet()
        val rightTokens = right.split(' ').filter(String::isNotBlank).toSet()
        if (leftTokens.isEmpty() || rightTokens.isEmpty()) return 0.0

        val tokenScore = leftTokens.intersect(rightTokens).size.toDouble() /
            maxOf(leftTokens.size, rightTokens.size)
        val longest = maxOf(left.length, right.length)
        val editScore = if (longest == 0) 1.0
            else 1.0 - levenshtein(left, right).toDouble() / longest
        val contains = if (left.contains(right) || right.contains(left)) {
            minOf(left.length, right.length).toDouble() / longest
        } else 0.0
        return maxOf(tokenScore, editScore, contains)
    }

    private fun phraseSimilarity(phrase: String, value: String): Double {
        if (phrase.isBlank() || value.isBlank()) return 0.0
        if (phrase == value || (" " + value + " ").contains(" " + phrase + " ") ||
            (" " + phrase + " ").contains(" " + value + " ")
        ) return 1.0
        val left = phrase.split(' ').filter(String::isNotBlank).toSet()
        val right = value.split(' ').filter(String::isNotBlank).toSet()
        if (left.isEmpty() || right.isEmpty()) return 0.0
        return left.intersect(right).size.toDouble() / maxOf(left.size, right.size)
    }

    private fun levenshtein(left: String, right: String): Int {
        if (left == right) return 0
        if (left.isEmpty()) return right.length
        if (right.isEmpty()) return left.length
        var previous = IntArray(right.length + 1) { it }
        for (i in left.indices) {
            val current = IntArray(right.length + 1)
            current[0] = i + 1
            for (j in right.indices) {
                val cost = if (left[i] == right[j]) 0 else 1
                current[j + 1] = minOf(
                    current[j] + 1,
                    previous[j + 1] + 1,
                    previous[j] + cost,
                )
            }
            previous = current
        }
        return previous[right.length]
    }

    private fun parseDuration(value: String?): Long? {
        val parts = value?.split(':')?.mapNotNull(String::toLongOrNull) ?: return null
        if (parts.size !in 2..3 || parts.any { it < 0 }) return null
        return if (parts.size == 2) parts[0] * 60L + parts[1]
        else parts[0] * 3_600L + parts[1] * 60L + parts[2]
    }

    private const val MIN_TITLE_SIMILARITY = 0.84
    private const val MIN_ARTIST_SIMILARITY = 0.72
    private const val MIN_TOTAL_SCORE = 0.84
    private const val AMBIGUITY_MARGIN = 0.035
    private const val MIN_MANUAL_CANDIDATE_SCORE = 0.45
}
