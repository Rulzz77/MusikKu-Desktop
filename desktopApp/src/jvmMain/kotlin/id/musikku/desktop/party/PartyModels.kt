package id.musikku.desktop.party

/**
 * Small, platform-neutral models matching the existing Listen Together server's
 * camelCase wire contract. Audio resolution remains local to each device: a
 * party shares the selected track and playhead, never an audio URL.
 */
data class PartyTrack(
    val videoId: String,
    val title: String = "",
    val artist: String = "",
    val thumbnailUrl: String? = null,
    val durationMs: Long? = null,
    val fromAutoplay: Boolean = false,
)

data class PartyMember(
    val memberId: String,
    val userId: String = "",
    val displayName: String = "",
    val avatarUrl: String? = null,
    val isHost: Boolean = false,
    val connected: Boolean = false,
    val joinedAtMs: Long = 0,
    val lastSeenMs: Long = 0,
)

/**
 * A position is anchored to the party server's clock, not the time a client
 * happened to receive the frame. This lets devices calculate the same playhead
 * despite network latency.
 */
data class PartyPlayback(
    val seq: Long = 0,
    val track: PartyTrack? = null,
    val queueSeq: Long = 0,
    val queueLength: Int = 0,
    val queueIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val anchorMs: Long = 0,
    val effectivePositionMs: Long = 0,
    val updatedBy: String? = null,
    val startedBy: String? = null,
    val startedByName: String? = null,
    val autoplayEnabled: Boolean = false,
    val updatedAtMs: Long = 0,
) {
    /**
     * Returns the playhead for a reading of the server clock.
     *
     * A future anchor is intentional: it represents a scheduled start, so the
     * playhead must remain at [positionMs] until the shared start instant.
     */
    fun positionAt(serverNowMs: Long): Long {
        val base = positionMs.coerceAtLeast(0L)
        val elapsed = if (isPlaying && serverNowMs > anchorMs) {
            serverNowMs - anchorMs
        } else {
            0L
        }
        val position = if (Long.MAX_VALUE - base < elapsed) Long.MAX_VALUE else base + elapsed
        val duration = track?.durationMs?.takeIf { it > 0L }
        return duration?.let(position::coerceAtMost) ?: position
    }
}

data class PartyQueue(
    val seq: Long = 0,
    val index: Int = -1,
    val items: List<PartyTrack> = emptyList(),
)

data class PartySnapshot(
    val code: String = "",
    val createdAtMs: Long = 0,
    val maxMembers: Int = 5,
    val hostOnlyControl: Boolean = false,
    val members: List<PartyMember> = emptyList(),
    val playback: PartyPlayback = PartyPlayback(),
    val queue: PartyQueue = PartyQueue(),
    val serverMs: Long = 0,
)

/** The token is a bearer credential and must never be written to logs or URLs. */
data class PartyMembership(
    val code: String,
    val token: String,
    val you: PartyMember,
    val party: PartySnapshot,
    val serverMs: Long = 0,
)

data class PartyPreview(
    val code: String = "",
    val hostName: String = "",
    val memberCount: Int = 0,
    val maxMembers: Int = 5,
    val isFull: Boolean = false,
    val members: List<PartyPreviewMember> = emptyList(),
)

data class PartyPreviewMember(
    val displayName: String = "",
    val avatarUrl: String? = null,
    val isHost: Boolean = false,
)
