package id.musikku.desktop.party

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PartyJsonCodecTest {
    @Test
    fun decodesMembershipAndNestedPartySnapshot() {
        val payload = PartyJsonCodec.parseObject(
            """
            {
              "code": "ABC123",
              "token": "secret-membership-token",
              "serverMs": 1757630000000,
              "you": {
                "memberId": "member-1",
                "userId": "user-1",
                "displayName": "Listener",
                "isHost": true,
                "connected": true
              },
              "party": {
                "code": "ABC123",
                "createdAtMs": 1757629999000,
                "maxMembers": 5,
                "hostOnlyControl": false,
                "members": [{
                  "memberId": "member-1",
                  "userId": "user-1",
                  "displayName": "Listener",
                  "isHost": true,
                  "connected": true,
                  "joinedAtMs": 1757630000000,
                  "lastSeenMs": 1757630000000
                }],
                "playback": {
                  "seq": 4,
                  "track": {
                    "videoId": "track-1",
                    "title": "Example",
                    "artist": "Artist",
                    "durationMs": 180000,
                    "fromAutoplay": false
                  },
                  "queueSeq": 2,
                  "queueLength": 3,
                  "queueIndex": 1,
                  "isPlaying": true,
                  "positionMs": 42000,
                  "anchorMs": 1757630000350,
                  "effectivePositionMs": 42000
                },
                "queue": {
                  "seq": 2,
                  "index": 1,
                  "items": [{"videoId":"track-1","title":"Example","artist":"Artist"}]
                }
              }
            }
            """.trimIndent(),
        )

        val membership = PartyJsonCodec.membership(payload)
        assertEquals("ABC123", membership.code)
        assertEquals("secret-membership-token", membership.token)
        assertTrue(membership.you.isHost)
        assertEquals(1, membership.party.members.size)
        assertEquals("track-1", membership.party.playback.track?.videoId)
        assertEquals(42_000L, membership.party.playback.positionMs)
        assertEquals(2L, membership.party.queue.seq)
        assertEquals(1757630000000L, membership.serverMs)
    }

    @Test
    fun encodesTrackAndQueueWithoutAudioUrl() {
        val track = PartyTrack(
            videoId = "track-2",
            title = "Example",
            artist = "Artist",
            durationMs = 90_000,
        )

        val json = PartyJsonCodec.trackJson(track).toString()
        assertTrue(json.contains("\"videoId\":\"track-2\""))
        assertFalse(json.contains("audioUrl", ignoreCase = true))
        assertFalse(json.contains("streamUrl", ignoreCase = true))
        assertEquals(1, PartyJsonCodec.tracksJson(listOf(track)).size)
    }

    @Test
    fun toleratesOptionalFieldsFromOlderServer() {
        val payload = PartyJsonCodec.parseObject(
            """
            {
              "code":"ABC123",
              "token":"token",
              "you":{"memberId":"member-1"},
              "party":{"code":"ABC123","members":[]}
            }
            """.trimIndent(),
        )
        val membership = PartyJsonCodec.membership(payload)
        assertFalse(membership.party.hostOnlyControl)
        assertNull(membership.party.playback.track)
        assertEquals(5, membership.party.maxMembers)
        assertEquals(0, membership.party.queue.items.size)
    }
}
