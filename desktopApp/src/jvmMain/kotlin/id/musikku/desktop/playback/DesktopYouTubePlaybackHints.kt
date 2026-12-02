package id.musikku.desktop.playback

import com.metrolist.innertubex.extraction.ContentHints

/**
 * Runtime capabilities of the Windows MPV playback backend.
 *
 * MPV can demux the muxed MP4/AAC progressive fallback used by InnerTubeX's
 * anonymous IOS_PRODUCER profile. It is intentionally left enabled as the
 * final fallback when adaptive clients require a PO-token provider that the
 * guest-only Desktop app does not have.
 *
 * HLS and SABR stay disabled here: this player path currently consumes direct
 * media URLs only. Bounded-range-only responses stay disabled until that path
 * is explicitly validated by the Desktop playback adapter.
 */
internal fun desktopYouTubePlaybackHints(): ContentHints =
    ContentHints(wantVideo = false).withStreamCapabilities(
        allowHls = false,
        allowSabr = false,
        allowBoundedRange = false,
        allowProgressive = true,
    )
