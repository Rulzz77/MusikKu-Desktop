package id.musikku.desktop.lyrics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopLyricsRepositoryTest {
    @Test
    fun parsesCentisecondAndMillisecondTimestamps() {
        val lines = DesktopLyricsRepository.parseLrc(
            """
            [ar:Artist]
            [00:01.25]First line
            [00:02.500][00:04.00]Second line
            """.trimIndent(),
        )

        assertEquals(3, lines.size)
        assertEquals(1_250L, lines[0].timeMs)
        assertEquals(2_500L, lines[1].timeMs)
        assertEquals(4_000L, lines[2].timeMs)
        assertEquals("Second line", lines[2].text)
        assertEquals(10_000L, lines[2].endMs)
    }

    @Test
    fun skipsMetadataAndBlankRowsAndSortsLyrics() {
        val lines = DesktopLyricsRepository.parseLrc(
            """
            [00:04.00]Later
            [ti:Song]
            [00:01.00]Earlier
            [00:02.00]
            """.trimIndent(),
        )

        assertEquals(listOf("Earlier", "Later"), lines.map { it.text })
        assertTrue(lines.zipWithNext().all { (a, b) -> a.timeMs <= b.timeMs })
    }

    @Test
    fun stripsOnlyCreditsAndPackagingFromSearchTitle() {
        assertEquals(
            "Dracula",
            DesktopLyricsRepository.cleanTitle("Dracula (feat. JENNIE) (Official Audio)"),
        )
        assertEquals(
            "Heat Waves (Slowed)",
            DesktopLyricsRepository.cleanTitle("Heat Waves (Slowed) (Official Video)"),
        )
    }

    @Test
    fun acceptsExactTitleArtistAndCloseRuntime() {
        assertTrue(
            DesktopLyricsRepository.candidateMatches(
                wantedTitle = "Golden Hour (Official Audio)",
                wantedArtist = "JVKE - Topic",
                wantedDurationMs = 209_000L,
                candidateTitle = "Golden Hour",
                candidateArtist = "JVKE",
                candidateDurationMs = 210_000L,
            ),
        )
    }

    @Test
    fun rejectsWrongTitleArtistAndRecordingDuration() {
        assertFalse(
            DesktopLyricsRepository.candidateMatches(
                wantedTitle = "Golden Hour",
                wantedArtist = "JVKE",
                wantedDurationMs = 209_000L,
                candidateTitle = "Golden",
                candidateArtist = "JVKE",
                candidateDurationMs = 209_000L,
            ),
        )
        assertFalse(
            DesktopLyricsRepository.candidateMatches(
                wantedTitle = "Golden Hour",
                wantedArtist = "JVKE",
                wantedDurationMs = 209_000L,
                candidateTitle = "Golden Hour",
                candidateArtist = "Cover Singer",
                candidateDurationMs = 209_000L,
            ),
        )
        assertFalse(
            DesktopLyricsRepository.candidateMatches(
                wantedTitle = "Golden Hour (Acoustic)",
                wantedArtist = "JVKE",
                wantedDurationMs = 209_000L,
                candidateTitle = "Golden Hour",
                candidateArtist = "JVKE",
                candidateDurationMs = 209_000L,
            ),
        )
        assertFalse(
            DesktopLyricsRepository.candidateMatches(
                wantedTitle = "Golden Hour",
                wantedArtist = "JVKE",
                wantedDurationMs = 209_000L,
                candidateTitle = "Golden Hour",
                candidateArtist = "JVKE",
                candidateDurationMs = 245_000L,
            ),
        )
    }
}
