package id.musikku.desktop.playback

import com.metrolist.innertubex.extraction.strategy.ClientSelectionRequest
import com.metrolist.innertubex.extraction.strategy.ContentAwareFallbackStrategy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopYouTubePlaybackHintsTest {
    @Test
    fun enablesOnlyTheProgressiveFallbackSupportedByTheCurrentMpvPath() {
        val hints = desktopYouTubePlaybackHints()

        assertFalse(hints.wantVideo)
        assertFalse(hints.allowHls)
        assertFalse(hints.allowSabr)
        assertFalse(hints.allowBoundedRange)
        assertTrue(hints.allowProgressive)
    }

    @Test
    fun keepsAnonymousProgressiveAudioAsTheLastClientFallback() {
        val result = ContentAwareFallbackStrategy().selectClients(
            ClientSelectionRequest(
                hints = desktopYouTubePlaybackHints(),
                authenticated = false,
                javaScriptRuntimeAvailable = false,
                webViewAvailable = false,
            ),
        )
        val selectedClientIds = result.candidates.mapNotNull { it.manifest?.id }

        assertTrue("IOS_PRODUCER" in selectedClientIds)
        assertEquals("IOS_PRODUCER", selectedClientIds.last())
        assertFalse("WEB_CREATOR" in selectedClientIds)
    }
}
