package id.musikku.desktop.party

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** Manual wire codec keeps the party protocol independent from UI and player code. */
internal object PartyJsonCodec {
    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
    }

    fun parseObject(raw: String): JsonObject =
        json.parseToJsonElement(raw).jsonObject

    fun membership(value: JsonObject): PartyMembership {
        val party = value["party"]?.jsonObject ?: error("Server response tidak memiliki snapshot party.")
        val you = value["you"]?.jsonObject?.toPartyMember()
            ?: error("Server response tidak memiliki identitas anggota.")
        val code = value.string("code").takeIf(String::isNotBlank)
            ?: error("Server response tidak memiliki kode party.")
        val token = value.string("token").takeIf(String::isNotBlank)
            ?: error("Server response tidak memiliki token party.")
        return PartyMembership(
            code = code,
            token = token,
            you = you,
            party = party.toPartySnapshot(),
            serverMs = value.long("serverMs"),
        )
    }

    fun preview(value: JsonObject): PartyPreview = PartyPreview(
        code = value.string("code"),
        hostName = value.string("hostName"),
        memberCount = value.int("memberCount"),
        maxMembers = value.int("maxMembers").takeIf { it > 0 } ?: 5,
        isFull = value.boolean("isFull"),
        members = value.array("members").mapNotNull { it.jsonObjectOrNull()?.toPreviewMember() },
    )

    fun partyTrack(value: JsonObject): PartyTrack? {
        val videoId = value.string("videoId")
        if (videoId.isBlank()) return null
        return PartyTrack(
            videoId = videoId,
            title = value.string("title"),
            artist = value.string("artist"),
            thumbnailUrl = value.nullableString("thumbnailUrl"),
            durationMs = value.nullableLong("durationMs"),
            fromAutoplay = value.boolean("fromAutoplay"),
        )
    }

    fun partyMember(value: JsonObject): PartyMember? = value.toPartyMemberOrNull()

    fun partyPlayback(value: JsonObject): PartyPlayback = value.toPartyPlayback()

    fun partyQueue(value: JsonObject): PartyQueue = value.toPartyQueue()

    fun partySnapshot(value: JsonObject): PartySnapshot = value.toPartySnapshot()

    fun joinBody(
        userId: String,
        deviceId: String,
        displayName: String,
        maxMembers: Int? = null,
        autoplayEnabled: Boolean? = null,
    ): String = buildJsonObject {
        put("userId", JsonPrimitive(userId))
        put("deviceId", JsonPrimitive(deviceId))
        put("displayName", JsonPrimitive(displayName))
        put("avatarUrl", JsonNull)
        maxMembers?.let { put("maxMembers", JsonPrimitive(it)) }
        autoplayEnabled?.let { put("autoplayEnabled", JsonPrimitive(it)) }
    }.toString()

    fun trackJson(track: PartyTrack): JsonObject = buildJsonObject {
        put("videoId", JsonPrimitive(track.videoId))
        put("title", JsonPrimitive(track.title))
        put("artist", JsonPrimitive(track.artist))
        put("thumbnailUrl", track.thumbnailUrl?.let(::JsonPrimitive) ?: JsonNull)
        put("durationMs", track.durationMs?.let(::JsonPrimitive) ?: JsonNull)
        put("fromAutoplay", JsonPrimitive(track.fromAutoplay))
    }

    fun tracksJson(tracks: List<PartyTrack>): JsonArray =
        buildJsonArray { tracks.forEach { add(trackJson(it)) } }

    fun serverError(raw: String, fallback: String): Pair<String, String> {
        val parsed = runCatching { parseObject(raw) }.getOrNull()
        return (parsed?.string("error")?.takeIf(String::isNotBlank) ?: "http_error") to
            (parsed?.string("message")?.takeIf(String::isNotBlank) ?: fallback)
    }

    private fun JsonObject.toPartyMember(): PartyMember =
        toPartyMemberOrNull() ?: error("Data anggota party tidak valid.")

    private fun JsonObject.toPartyMemberOrNull(): PartyMember? {
        val memberId = string("memberId").takeIf(String::isNotBlank) ?: return null
        return PartyMember(
            memberId = memberId,
            userId = string("userId"),
            displayName = string("displayName"),
            avatarUrl = nullableString("avatarUrl"),
            isHost = boolean("isHost"),
            connected = boolean("connected"),
            joinedAtMs = long("joinedAtMs"),
            lastSeenMs = long("lastSeenMs"),
        )
    }

    private fun JsonObject.toPreviewMember(): PartyPreviewMember = PartyPreviewMember(
        displayName = string("displayName"),
        avatarUrl = nullableString("avatarUrl"),
        isHost = boolean("isHost"),
    )

    private fun JsonObject.toPartyPlayback(): PartyPlayback = PartyPlayback(
        seq = long("seq"),
        track = this["track"]?.jsonObjectOrNull()?.let(::partyTrack),
        queueSeq = long("queueSeq"),
        queueLength = int("queueLength"),
        queueIndex = int("queueIndex", -1),
        isPlaying = boolean("isPlaying"),
        positionMs = long("positionMs"),
        anchorMs = long("anchorMs"),
        effectivePositionMs = long("effectivePositionMs"),
        updatedBy = nullableString("updatedBy"),
        startedBy = nullableString("startedBy"),
        startedByName = nullableString("startedByName"),
        autoplayEnabled = boolean("autoplayEnabled"),
        updatedAtMs = long("updatedAtMs"),
    )

    private fun JsonObject.toPartyQueue(): PartyQueue = PartyQueue(
        seq = long("seq"),
        index = int("index", -1),
        items = array("items").mapNotNull { item -> item.jsonObjectOrNull()?.let(::partyTrack) },
    )

    private fun JsonObject.toPartySnapshot(): PartySnapshot = PartySnapshot(
        code = string("code"),
        createdAtMs = long("createdAtMs"),
        maxMembers = int("maxMembers", 5).coerceAtLeast(1),
        hostOnlyControl = boolean("hostOnlyControl"),
        members = array("members").mapNotNull { it.jsonObjectOrNull()?.toPartyMemberOrNull() },
        playback = this["playback"]?.jsonObjectOrNull()?.toPartyPlayback() ?: PartyPlayback(),
        queue = this["queue"]?.jsonObjectOrNull()?.toPartyQueue() ?: PartyQueue(),
        serverMs = long("serverMs"),
    )

    private fun JsonObject.string(key: String): String =
        this[key]?.jsonPrimitive?.contentOrNull.orEmpty()

    private fun JsonObject.nullableString(key: String): String? =
        this[key]?.takeUnless { it == JsonNull }?.jsonPrimitive?.contentOrNull

    private fun JsonObject.long(key: String, default: Long = 0L): Long =
        this[key]?.jsonPrimitive?.longOrNull ?: default

    private fun JsonObject.nullableLong(key: String): Long? =
        this[key]?.takeUnless { it == JsonNull }?.jsonPrimitive?.longOrNull

    private fun JsonObject.int(key: String, default: Int = 0): Int =
        this[key]?.jsonPrimitive?.intOrNull ?: default

    private fun JsonObject.boolean(key: String): Boolean =
        this[key]?.jsonPrimitive?.booleanOrNull ?: false

    private fun JsonObject.array(key: String): List<JsonElement> =
        runCatching { this[key]?.jsonArray?.toList().orEmpty() }.getOrDefault(emptyList())

    private fun JsonElement.jsonObjectOrNull(): JsonObject? =
        runCatching { jsonObject }.getOrNull()
}
