package id.musikku.desktop.spotify

import id.musikku.desktop.search.MusicSearchEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SpotifyTrackMatcherTest {
    private fun source(
        title: String = "Levitating",
        credits: List<String> = listOf("Dua Lipa"),
        durationMs: Long? = 203000L,
    ) = SpotifySourceTrack(
        title = title,
        artist = credits.joinToString(", "),
        durationMs = durationMs,
        album = "Future Nostalgia",
        spotifyId = "spotify-track-id",
        leadArtist = credits.firstOrNull(),
        artistCredits = credits,
    )

    private fun candidate(
        id: String = "youtube-1",
        title: String = "Levitating",
        artist: String = "Dua Lipa",
        duration: String? = "3:23",
    ) = MusicSearchEntry.Track(
        videoId = id,
        title = title,
        artist = artist,
        thumbnailUrl = null,
        durationText = duration,
    )

    @Test
    fun acceptsMatchingTitleArtistAndRuntime() {
        assertEquals(
            candidate(),
            SpotifyTrackMatcher.bestMatch(source(), listOf(candidate())),
        )
    }

    @Test
    fun rejectsWrongArtistEvenWhenTitleMatchesExactly() {
        assertNull(
            SpotifyTrackMatcher.bestMatch(
                source(),
                listOf(candidate(artist = "Different Singer")),
            ),
        )
    }

    @Test
    fun rejectsDifferentRecordingVersion() {
        assertNull(
            SpotifyTrackMatcher.bestMatch(
                source(title = "Song (Acoustic)"),
                listOf(candidate(title = "Song")),
            ),
        )
    }

    @Test
    fun rejectsRuntimeThatIsTooFarAway() {
        assertNull(
            SpotifyTrackMatcher.bestMatch(
                source(),
                listOf(candidate(duration = "4:15")),
            ),
        )
    }

    @Test
    fun refusesTwoEquallyPlausibleMatches() {
        val first = candidate(id = "youtube-a")
        val second = candidate(id = "youtube-b")
        assertNull(SpotifyTrackMatcher.bestMatch(source(), listOf(first, second)))
    }

    @Test
    fun recognizesStructuredSecondaryArtistCredit() {
        val target = source(
            title = "Bogoh Kasaha",
            credits = listOf("Gasentra Pajampangan", "Friska"),
            durationMs = 341000L,
        )
        val wrong = candidate(
            id = "wrong",
            title = "Bogoh Kasaha - Nanih",
            artist = "Gasentra Pajampangan",
            duration = "5:41",
        )
        val right = candidate(
            id = "right",
            title = "Bogoh Kasaha - Friska",
            artist = "Gasentra Pajampangan, Friska",
            duration = "5:41",
        )

        assertEquals(right, SpotifyTrackMatcher.bestMatch(target, listOf(wrong, right)))
    }

    @Test
    fun matchesStructuredSingerSuffixButRejectsAnUncreditedSingerSuffix() {
        val target = source(
            title = "Bogoh Kasaha",
            credits = listOf("Gasentra Pajampangan", "Friska"),
            durationMs = 341000L,
        )
        val correct = candidate(
            id = "correct-singer",
            title = "Bogoh Kasaha - Friska",
            artist = "Gasentra Pajampangan",
            duration = "5:41",
        )
        val wrong = candidate(
            id = "wrong-singer",
            title = "Bogoh Kasaha - Nanih",
            artist = "Gasentra Pajampangan",
            duration = "5:41",
        )

        assertEquals(correct, SpotifyTrackMatcher.bestMatch(target, listOf(wrong, correct)))
    }

    @Test
    fun manualRankingCanOfferCandidatesThatNeedHumanReview() {
        val target = source()
        val closeButNotAutomatic = candidate(
            id = "manual-choice",
            title = "Levitating Live Session",
            artist = "Dua Lipa",
            duration = "3:23",
        )
        val ranked = SpotifyTrackMatcher.rankCandidates(target, listOf(closeButNotAutomatic))
        assertTrue(ranked.isNotEmpty())
    }
}
